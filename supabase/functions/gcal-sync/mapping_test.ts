import { assertEquals } from "jsr:@std/assert@1";
import {
  addMinutesLocal, differs, eventIdForTask, eventToFields, isRecurring, taskToEvent, type TaskRow, toLocal,
} from "./mapping.ts";

const TZ = "America/Argentina/Buenos_Aires";
const task = (o: Partial<TaskRow> = {}): TaskRow => ({
  id: "053193f1-59d7-4647-96e1-62f2648245cd", user_id: "u", title: "Pagar expensas", status: "TODO",
  priority: "MUST", size: "M", due_date: "2026-12-18", due_time: "10:00:00", notes: "", deleted: false,
  updated_at: "2026-12-18T10:00:00Z", gcal_event_id: null, ...o,
});

Deno.test("id de evento válido en base32hex", () => {
  const id = eventIdForTask(task().id);
  assertEquals(/^[0-9a-v]{5,1024}$/.test(id), true);
});

Deno.test("tarea con hora -> evento con duración según talle", () => {
  const ev = taskToEvent(task({ size: "L", due_time: "23:30:00" }), TZ)!;
  assertEquals(ev.start, { dateTime: "2026-12-18T23:30:00", timeZone: TZ });
  assertEquals(ev.end, { dateTime: "2026-12-19T01:30:00", timeZone: TZ });
});

Deno.test("tarea sin hora -> evento de día completo; Done lleva ✓", () => {
  const ev = taskToEvent(task({ due_time: null, status: "DONE" }), TZ)!;
  assertEquals(ev.start, { date: "2026-12-18" });
  assertEquals(ev.end, { date: "2026-12-19" });
  assertEquals(ev.summary, "✓ Pagar expensas");
});

Deno.test("sin fecha o borrada -> sin evento", () => {
  assertEquals(taskToEvent(task({ due_date: null, due_time: null }), TZ), null);
  assertEquals(taskToEvent(task({ deleted: true }), TZ), null);
});

Deno.test("evento -> campos en hora local", () => {
  const f = eventToFields({ summary: "✓ Pagar expensas", start: { dateTime: "2026-12-18T13:00:00Z" } }, TZ);
  assertEquals(f, { title: "Pagar expensas", due_date: "2026-12-18", due_time: "10:00", notes: "", deleted: false });
  assertEquals(eventToFields({ status: "cancelled" }, TZ).deleted, true);
});

Deno.test("ida y vuelta sin cambios no genera escritura", () => {
  const t = task();
  const ev = taskToEvent(t, TZ)!;
  // Google devuelve dateTime con offset
  const back = eventToFields({ ...ev, start: { dateTime: "2026-12-18T10:00:00-03:00" } }, TZ);
  assertEquals(differs(t, back), false);
  assertEquals(differs(t, { ...back, title: "Otra" }), true);
});

Deno.test("utilidades", () => {
  assertEquals(addMinutesLocal("2026-12-31", "23:50", 15), "2027-01-01T00:05:00");
  assertEquals(toLocal("2026-12-18T02:00:00Z", TZ), { date: "2026-12-17", time: "23:00" });
  assertEquals(isRecurring({ recurringEventId: "x" }), true);
});
