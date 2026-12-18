// Mapeo puro tarea <-> evento de Google Calendar (sin red ni base: testeable con `deno test`).

export interface TaskRow {
  id: string;
  user_id: string;
  title: string;
  status: "TODO" | "DOING" | "DONE";
  priority: string | null;
  size: "XS" | "S" | "M" | "L" | "XL" | null;
  due_date: string | null; // yyyy-mm-dd
  due_time: string | null; // HH:MM[:SS]
  notes: string;
  deleted: boolean;
  updated_at: string;
  gcal_event_id: string | null;
}

export interface EventTime {
  date?: string;
  dateTime?: string;
  timeZone?: string;
}

export interface GEvent {
  id?: string;
  status?: string;
  summary?: string;
  description?: string;
  start?: EventTime;
  end?: EventTime;
  updated?: string;
  recurrence?: string[];
  recurringEventId?: string;
  extendedProperties?: { private?: Record<string, string> };
}

/** Campos de la tarea que vienen del calendario. Prioridad, talle y estado son solo del ToDo. */
export interface EventFields {
  title: string;
  due_date: string | null;
  due_time: string | null; // HH:MM
  notes: string;
  deleted: boolean;
}

export const DONE_PREFIX = "✓ ";
export const TASK_ID_PROP = "dailyTodoTaskId";
const MINUTES_BY_SIZE: Record<string, number> = { XS: 15, S: 30, M: 60, L: 120, XL: 240 };
const DEFAULT_MINUTES = 30;

/**
 * Id de evento determinístico a partir del uuid de la tarea. Google acepta ids en base32hex
 * (0-9, a-v) de 5 a 1024 caracteres; el hex del uuid cumple. Hace idempotente la creación.
 */
export function eventIdForTask(taskId: string): string {
  return taskId.replace(/-/g, "").toLowerCase();
}

function hhmm(t: string): string {
  return t.slice(0, 5);
}

/** Suma minutos a una fecha-hora local "naive" (sin zona) y la devuelve en el mismo formato. */
export function addMinutesLocal(date: string, time: string, minutes: number): string {
  const [y, mo, d] = date.split("-").map(Number);
  const [h, mi] = time.split(":").map(Number);
  const dt = new Date(Date.UTC(y, mo - 1, d, h, mi + minutes));
  return dt.toISOString().slice(0, 16) + ":00";
}

export function nextDay(date: string): string {
  const [y, mo, d] = date.split("-").map(Number);
  return new Date(Date.UTC(y, mo - 1, d + 1)).toISOString().slice(0, 10);
}

/** Evento que debería existir para la tarea, o null si no corresponde ninguno (sin fecha o borrada). */
export function taskToEvent(t: TaskRow, timeZone: string): GEvent | null {
  if (t.deleted || !t.due_date) return null;
  const summary = (t.status === "DONE" ? DONE_PREFIX : "") + t.title;
  const base: GEvent = {
    status: "confirmed",
    summary,
    description: t.notes || "",
    extendedProperties: { private: { [TASK_ID_PROP]: t.id } },
  };
  if (t.due_time) {
    const start = `${t.due_date}T${hhmm(t.due_time)}:00`;
    const end = addMinutesLocal(t.due_date, hhmm(t.due_time), MINUTES_BY_SIZE[t.size ?? ""] ?? DEFAULT_MINUTES);
    return { ...base, start: { dateTime: start, timeZone }, end: { dateTime: end, timeZone } };
  }
  return { ...base, start: { date: t.due_date }, end: { date: nextDay(t.due_date) } };
}

/** Convierte un instante RFC3339 a fecha y hora locales de la zona dada. */
export function toLocal(dateTime: string, timeZone: string): { date: string; time: string } {
  const parts = new Intl.DateTimeFormat("en-CA", {
    timeZone, year: "numeric", month: "2-digit", day: "2-digit", hour: "2-digit", minute: "2-digit", hourCycle: "h23",
  }).formatToParts(new Date(dateTime));
  const p = Object.fromEntries(parts.map((x) => [x.type, x.value]));
  return { date: `${p.year}-${p.month}-${p.day}`, time: `${p.hour}:${p.minute}` };
}

/** Recurrentes no se importan: una tarea por ocurrencia no tiene sentido en un ToDo diario. */
export function isRecurring(ev: GEvent): boolean {
  return Boolean(ev.recurrence?.length || ev.recurringEventId);
}

export function eventToFields(ev: GEvent, timeZone: string): EventFields {
  if (ev.status === "cancelled") {
    return { title: "", due_date: null, due_time: null, notes: "", deleted: true };
  }
  let title = (ev.summary ?? "").trim();
  if (title.startsWith(DONE_PREFIX.trim())) title = title.slice(DONE_PREFIX.trim().length).trim();
  if (!title) title = "(sin título)";
  let due_date: string | null = null;
  let due_time: string | null = null;
  if (ev.start?.date) {
    due_date = ev.start.date;
  } else if (ev.start?.dateTime) {
    const l = toLocal(ev.start.dateTime, timeZone);
    due_date = l.date;
    due_time = l.time;
  }
  return { title, due_date, due_time, notes: ev.description ?? "", deleted: false };
}

/** ¿Aplicar estos campos cambiaría la tarea? (evita escrituras y loops innecesarios) */
export function differs(t: TaskRow, f: EventFields): boolean {
  if (f.deleted) return !t.deleted;
  return t.deleted ||
    t.title !== f.title ||
    t.due_date !== f.due_date ||
    (t.due_time ? hhmm(t.due_time) : null) !== f.due_time ||
    (t.notes ?? "") !== f.notes;
}

export function sameTitle(a: string, b: string): boolean {
  const n = (s: string) => s.trim().toLowerCase().replace(/\s+/g, " ");
  return n(a) === n(b);
}
