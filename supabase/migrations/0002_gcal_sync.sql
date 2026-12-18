-- Sincronización Google Calendar <-> tareas por polling (sin webhooks).
--   Calendar -> ToDo: pg_cron cada 5 min llama a la Edge Function gcal-sync (events.list + syncToken).
--   ToDo -> Calendar: trigger sobre tasks llama a la misma función con el id de la tarea (pg_net).
-- Anti-loop: gcal_fingerprint guarda el hash de los campos sincronizables en el último sync.
-- Requiere, fuera de este archivo (ver README), el secret de Vault `gcal_sync_url`.

create extension if not exists pg_net with schema extensions;
create extension if not exists pg_cron;

alter table public.tasks
    add column if not exists gcal_event_id    text,
    add column if not exists gcal_fingerprint text;

create unique index if not exists tasks_user_gcal_event_idx
    on public.tasks (user_id, gcal_event_id) where gcal_event_id is not null;

-- Estado del polling por calendario (solo service_role: RLS activo y sin políticas).
create table if not exists public.gcal_sync_state (
    calendar_id   text primary key,
    sync_token    text,
    last_pull_at  timestamptz,
    last_error    text,
    last_error_at timestamptz
);
alter table public.gcal_sync_state enable row level security;
revoke all on public.gcal_sync_state from anon, authenticated;

-- Hash de lo que se refleja en el calendario (prioridad no: no tiene equivalente en el evento).
create or replace function public.task_gcal_fingerprint(t public.tasks)
returns text
language sql
immutable
set search_path = ''
as $$
    select md5(jsonb_build_array(t.title, t.status, t.size, t.due_date, t.due_time, t.notes, t.deleted)::text)
$$;

-- Cuando escribe la sincronización (flag de transacción app.gcal_sync), el hash queda al día
-- y el trigger AFTER no vuelve a mandar el cambio al calendario.
create or replace function public.tasks_gcal_before()
returns trigger
language plpgsql
set search_path = ''
as $$
begin
    if current_setting('app.gcal_sync', true) = 'on' then
        new.gcal_fingerprint := public.task_gcal_fingerprint(new);
    end if;
    return new;
end;
$$;

drop trigger if exists tasks_gcal_before on public.tasks;
create trigger tasks_gcal_before
    before insert or update on public.tasks
    for each row execute function public.tasks_gcal_before();

-- Llama a la Edge Function (asincrónico: pg_net envía después del commit).
create or replace function public.gcal_sync_invoke(p_task uuid default null)
returns bigint
language plpgsql
security definer
set search_path = ''
as $$
declare
    v_url    text;
    v_secret text;
begin
    select decrypted_secret into v_url from vault.decrypted_secrets where name = 'gcal_sync_url';
    select decrypted_secret into v_secret from vault.decrypted_secrets where name = 'gcal_sync_secret';
    if v_url is null or v_secret is null then
        return null;
    end if;
    return net.http_post(
        url := v_url,
        body := case when p_task is null then '{}'::jsonb else jsonb_build_object('task_id', p_task) end,
        headers := jsonb_build_object('Content-Type', 'application/json', 'x-sync-secret', v_secret),
        timeout_milliseconds := 60000
    );
end;
$$;

create or replace function public.tasks_gcal_after()
returns trigger
language plpgsql
security definer
set search_path = ''
as $$
begin
    perform public.gcal_sync_invoke(new.id);
    return null;
end;
$$;

drop trigger if exists tasks_gcal_after on public.tasks;
create trigger tasks_gcal_after
    after insert or update on public.tasks
    for each row
    when (public.task_gcal_fingerprint(new) is distinct from new.gcal_fingerprint)
    execute function public.tasks_gcal_after();

-- ---- RPCs de la Edge Function (solo service_role) ----

create or replace function public.gcal_check_secret(p text)
returns boolean
language sql
stable
security definer
set search_path = ''
as $$
    select exists (select 1 from vault.decrypted_secrets where name = 'gcal_sync_secret' and decrypted_secret = p)
$$;

create or replace function public.gcal_pending_tasks(p_user uuid, p_task uuid default null, p_limit int default 100)
returns table (task jsonb, fingerprint text)
language sql
stable
security definer
set search_path = ''
as $$
    select to_jsonb(t), public.task_gcal_fingerprint(t)
    from public.tasks t
    where t.user_id = p_user
      and (p_task is null or t.id = p_task)
      and public.task_gcal_fingerprint(t) is distinct from t.gcal_fingerprint
    order by t.updated_at
    limit p_limit
$$;

-- Guarda el evento y el hash de lo que efectivamente se subió. Si la tarea cambió mientras
-- tanto, el hash no coincide y el trigger la vuelve a mandar.
create or replace function public.gcal_mark_pushed(p_task uuid, p_event text, p_fingerprint text)
returns void
language sql
security definer
set search_path = ''
as $$
    update public.tasks set gcal_event_id = p_event, gcal_fingerprint = p_fingerprint where id = p_task
$$;

-- Aplica un cambio que viene del calendario (alta o modificación parcial).
create or replace function public.gcal_apply_event(p jsonb)
returns void
language plpgsql
security definer
set search_path = ''
as $$
declare
    v_id uuid := (p ->> 'id')::uuid;
begin
    perform set_config('app.gcal_sync', 'on', true);
    if exists (select 1 from public.tasks where id = v_id) then
        update public.tasks t set
            title         = coalesce(p ->> 'title', t.title),
            due_date      = case when p ? 'due_date' then (p ->> 'due_date')::date else t.due_date end,
            due_time      = case when p ? 'due_time' then (p ->> 'due_time')::time else t.due_time end,
            notes         = coalesce(p ->> 'notes', t.notes),
            deleted       = coalesce((p ->> 'deleted')::boolean, t.deleted),
            updated_at    = coalesce((p ->> 'updated_at')::timestamptz, now()),
            gcal_event_id = coalesce(p ->> 'gcal_event_id', t.gcal_event_id)
        where t.id = v_id and t.user_id = (p ->> 'user_id')::uuid;
    else
        insert into public.tasks (id, user_id, title, due_date, due_time, notes, updated_at, gcal_event_id)
        values (v_id, (p ->> 'user_id')::uuid, p ->> 'title', (p ->> 'due_date')::date, (p ->> 'due_time')::time,
                coalesce(p ->> 'notes', ''), coalesce((p ->> 'updated_at')::timestamptz, now()), p ->> 'gcal_event_id');
    end if;
    perform set_config('app.gcal_sync', 'off', true);
end;
$$;

revoke execute on function public.gcal_sync_invoke(uuid)                from public, anon, authenticated;
revoke execute on function public.tasks_gcal_after()                    from public, anon, authenticated;
revoke execute on function public.tasks_gcal_before()                   from public, anon, authenticated;
revoke execute on function public.gcal_check_secret(text)               from public, anon, authenticated;
revoke execute on function public.gcal_pending_tasks(uuid, uuid, int)   from public, anon, authenticated;
revoke execute on function public.gcal_mark_pushed(uuid, text, text)    from public, anon, authenticated;
revoke execute on function public.gcal_apply_event(jsonb)               from public, anon, authenticated;
grant execute on function public.gcal_check_secret(text)                to service_role;
grant execute on function public.gcal_pending_tasks(uuid, uuid, int)    to service_role;
grant execute on function public.gcal_mark_pushed(uuid, text, text)     to service_role;
grant execute on function public.gcal_apply_event(jsonb)                to service_role;

-- Secreto compartido entre pg_net y la función: se genera acá y nunca sale de la base.
do $$
begin
    if not exists (select 1 from vault.secrets where name = 'gcal_sync_secret') then
        perform vault.create_secret(encode(extensions.gen_random_bytes(32), 'hex'), 'gcal_sync_secret',
                                    'Daily todo: autenticación entre pg_net y la Edge Function gcal-sync');
    end if;
end;
$$;

-- Polling cada 5 minutos.
select cron.unschedule('gcal-sync') where exists (select 1 from cron.job where jobname = 'gcal-sync');
select cron.schedule('gcal-sync', '*/5 * * * *', 'select public.gcal_sync_invoke()');
