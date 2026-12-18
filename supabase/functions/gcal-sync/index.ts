// Sincronización Google Calendar <-> tareas (polling, sin webhooks).
//
//  - Sin body (pg_cron cada 5 min): sube las tareas con cambios pendientes y después trae
//    el diff del calendario con events.list + syncToken.
//  - Con {"task_id": ...} (trigger de la tabla tasks vía pg_net): solo sube esa tarea.
//
// Anti-loop: cada tarea guarda `gcal_fingerprint` = hash de sus campos sincronizables en el
// último sync. El trigger solo dispara si el hash actual difiere; lo que escribe esta función
// deja el hash al día, así que no se re-dispara. En el pull, si el evento no cambia ningún campo,
// no se escribe nada.
import "jsr:@supabase/functions-js/edge-runtime.d.ts";
import { createClient, type SupabaseClient } from "jsr:@supabase/supabase-js@2";
import { accessToken, Calendar, GoogleError } from "./google.ts";
import {
  differs, eventIdForTask, eventToFields, isRecurring, sameTitle, TASK_ID_PROP, taskToEvent, type GEvent, type TaskRow,
} from "./mapping.ts";

const env = (k: string, d?: string) => Deno.env.get(k) ?? d;
const CALENDAR_ID = env("GCAL_CALENDAR_ID", "primary")!;
const TIME_ZONE = env("GCAL_TIMEZONE", "America/Argentina/Buenos_Aires")!;
/** Eventos nuevos del calendario se importan como tareas solo si empiezan desde hace N días. */
const IMPORT_DAYS_BACK = Number(env("GCAL_IMPORT_DAYS_BACK", "1"));

const json = (body: unknown, status = 200) =>
  new Response(JSON.stringify(body), { status, headers: { "Content-Type": "application/json" } });

Deno.serve(async (req) => {
  const db = createClient(Deno.env.get("SUPABASE_URL")!, Deno.env.get("SUPABASE_SERVICE_ROLE_KEY")!, {
    auth: { persistSession: false },
  });

  // Autenticación propia: secreto compartido guardado en Vault (lo lee también pg_net).
  const secret = req.headers.get("x-sync-secret") ?? "";
  const { data: ok } = await db.rpc("gcal_check_secret", { p: secret });
  if (!ok) return json({ error: "unauthorized" }, 401);

  const [clientId, clientSecret, refreshToken] = ["GOOGLE_CLIENT_ID", "GOOGLE_CLIENT_SECRET", "GOOGLE_REFRESH_TOKEN"].map((k) => env(k));
  if (!clientId || !clientSecret || !refreshToken) return json({ skipped: "Google no configurado (faltan secrets)" });

  const body = await req.json().catch(() => ({})) as { task_id?: string };
  const stats = { pushed: 0, deletedEvents: 0, imported: 0, updated: 0, skipped: 0 };
  try {
    const userId = await resolveUserId(db);
    const cal = new Calendar(await accessToken(clientId, clientSecret, refreshToken), CALENDAR_ID);
    await push(db, cal, userId, body.task_id ?? null, stats);
    if (!body.task_id) await pull(db, cal, userId, stats);
    return json(stats);
  } catch (e) {
    const msg = e instanceof Error ? e.message : String(e);
    console.error(msg);
    await db.from("gcal_sync_state").upsert({ calendar_id: CALENDAR_ID, last_error: msg, last_error_at: new Date().toISOString() });
    return json({ error: msg, ...stats }, 500);
  }
});

/** GCAL_USER_ID o, si no está, el único usuario del proyecto. */
async function resolveUserId(db: SupabaseClient): Promise<string> {
  const fromEnv = env("GCAL_USER_ID");
  if (fromEnv) return fromEnv;
  const { data, error } = await db.auth.admin.listUsers({ perPage: 2 });
  if (error) throw error;
  if (data.users.length !== 1) throw new Error("Hay más de un usuario: configurá el secret GCAL_USER_ID");
  return data.users[0].id;
}

// ---------- ToDo -> Calendar ----------

async function push(db: SupabaseClient, cal: Calendar, userId: string, taskId: string | null, stats: Record<string, number>) {
  const { data, error } = await db.rpc("gcal_pending_tasks", { p_user: userId, p_task: taskId, p_limit: 100 });
  if (error) throw error;
  for (const row of (data ?? []) as { task: TaskRow; fingerprint: string }[]) {
    const t = row.task;
    const desired = taskToEvent(t, TIME_ZONE);
    let eventId = t.gcal_event_id;
    if (!desired) {
      if (eventId) {
        await cal.delete(eventId);
        stats.deletedEvents++;
      }
      eventId = null;
    } else if (eventId && eventId !== eventIdForTask(t.id)) {
      // Evento importado desde el calendario: se edita el original.
      try {
        await cal.patch(eventId, desired);
      } catch (e) {
        if (!(e instanceof GoogleError) || (e.status !== 404 && e.status !== 410)) throw e;
        eventId = await cal.upsert(eventIdForTask(t.id), desired);
      }
      stats.pushed++;
    } else {
      eventId = await cal.upsert(eventIdForTask(t.id), desired);
      stats.pushed++;
    }
    const { error: markErr } = await db.rpc("gcal_mark_pushed", { p_task: t.id, p_event: eventId, p_fingerprint: row.fingerprint });
    if (markErr) throw markErr;
  }
}

// ---------- Calendar -> ToDo ----------

async function pull(db: SupabaseClient, cal: Calendar, userId: string, stats: Record<string, number>) {
  const { data: state } = await db.from("gcal_sync_state").select("sync_token").eq("calendar_id", CALENDAR_ID).maybeSingle();
  let syncToken: string | undefined = state?.sync_token ?? undefined;
  let pageToken: string | undefined;
  let nextSyncToken: string | undefined;

  do {
    let page;
    try {
      page = await cal.list({ syncToken, pageToken });
    } catch (e) {
      if (e instanceof GoogleError && e.status === 410 && syncToken) {
        // Token vencido: sincronización completa.
        syncToken = undefined;
        pageToken = undefined;
        continue;
      }
      throw e;
    }
    for (const ev of page.items ?? []) await applyEvent(db, userId, ev, stats);
    pageToken = page.nextPageToken;
    nextSyncToken = page.nextSyncToken ?? nextSyncToken;
  } while (pageToken);

  await db.from("gcal_sync_state").upsert({
    calendar_id: CALENDAR_ID, sync_token: nextSyncToken ?? syncToken ?? null,
    last_pull_at: new Date().toISOString(), last_error: null, last_error_at: null,
  });
}

async function findLinked(db: SupabaseClient, userId: string, ev: GEvent): Promise<TaskRow | null> {
  const byProp = ev.extendedProperties?.private?.[TASK_ID_PROP];
  const q = db.from("tasks").select("*").eq("user_id", userId);
  const { data } = byProp
    ? await q.eq("id", byProp).maybeSingle()
    : await q.eq("gcal_event_id", ev.id!).maybeSingle();
  return (data as TaskRow) ?? null;
}

async function applyEvent(db: SupabaseClient, userId: string, ev: GEvent, stats: Record<string, number>) {
  if (!ev.id || isRecurring(ev)) return void stats.skipped++;
  const fields = eventToFields(ev, TIME_ZONE);
  const updatedAt = ev.updated ?? new Date().toISOString();
  let task = await findLinked(db, userId, ev);

  if (!task) {
    if (fields.deleted || !fields.due_date) return void stats.skipped++;
    const cutoff = new Date(Date.now() - IMPORT_DAYS_BACK * 86_400_000).toISOString().slice(0, 10);
    if (fields.due_date < cutoff) return void stats.skipped++;
    // Evita duplicados con tareas ya existentes (p. ej. las que creó la sincronización anterior).
    const { data: twins } = await db.from("tasks").select("*")
      .eq("user_id", userId).eq("due_date", fields.due_date).eq("deleted", false).is("gcal_event_id", null);
    task = ((twins ?? []) as TaskRow[]).find((t) => sameTitle(t.title, fields.title)) ?? null;
    if (!task) {
      const { error } = await db.rpc("gcal_apply_event", {
        p: { id: crypto.randomUUID(), user_id: userId, ...fields, updated_at: updatedAt, gcal_event_id: ev.id },
      });
      if (error) throw error;
      return void stats.imported++;
    }
  }

  // Gana el cambio más nuevo: si la tarea se editó después que el evento, la tarea manda (push).
  if (new Date(task.updated_at) > new Date(updatedAt) && task.gcal_event_id) return void stats.skipped++;
  if (!differs(task, fields) && task.gcal_event_id === ev.id) return void stats.skipped++;
  const { error } = await db.rpc("gcal_apply_event", {
    p: { id: task.id, user_id: userId, ...(fields.deleted ? { deleted: true } : fields), updated_at: updatedAt, gcal_event_id: ev.id },
  });
  if (error) throw error;
  stats.updated++;
}
