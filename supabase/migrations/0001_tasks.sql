-- Daily Todo: tabla de tareas con RLS por usuario.
-- Ejecutar una vez en Supabase > SQL Editor (o `supabase db push`).

create table if not exists public.tasks (
    id           uuid primary key default gen_random_uuid(),
    user_id      uuid not null default auth.uid() references auth.users (id) on delete cascade,
    title        text not null check (length(trim(title)) > 0),
    status       text not null default 'TODO' check (status in ('TODO', 'DOING', 'DONE')),
    priority     text check (priority in ('MUST', 'SHOULD', 'COULD', 'WONT')),
    size         text check (size in ('XS', 'S', 'M', 'L', 'XL')),
    due_date     date,
    due_time     time,
    notes        text not null default '',
    completed_at timestamptz,
    created_at   timestamptz not null default now(),
    -- updated_at lo fija el cliente (last-write-wins entre dispositivos / cambios offline).
    updated_at   timestamptz not null default now(),
    -- Borrado lógico (tombstone) para que los borrados offline se propaguen.
    deleted      boolean not null default false,
    -- Cursor de sincronización incremental: lo fija SIEMPRE el servidor.
    synced_at    timestamptz not null default clock_timestamp(),
    constraint time_requires_date check (due_time is null or due_date is not null)
);

create index if not exists tasks_user_synced_idx on public.tasks (user_id, synced_at);
create index if not exists tasks_user_due_idx on public.tasks (user_id, due_date) where not deleted;

create or replace function public.tasks_set_synced_at()
returns trigger
language plpgsql
set search_path = ''
as $$
begin
    new.synced_at := clock_timestamp();
    return new;
end;
$$;

drop trigger if exists tasks_synced_at on public.tasks;
create trigger tasks_synced_at
    before insert or update on public.tasks
    for each row execute function public.tasks_set_synced_at();

-- Row Level Security: cada usuario ve y modifica solo sus filas.
alter table public.tasks enable row level security;

drop policy if exists "tasks_select_own" on public.tasks;
create policy "tasks_select_own" on public.tasks
    for select to authenticated using ((select auth.uid()) = user_id);

drop policy if exists "tasks_insert_own" on public.tasks;
create policy "tasks_insert_own" on public.tasks
    for insert to authenticated with check ((select auth.uid()) = user_id);

drop policy if exists "tasks_update_own" on public.tasks;
create policy "tasks_update_own" on public.tasks
    for update to authenticated
    using ((select auth.uid()) = user_id)
    with check ((select auth.uid()) = user_id);

drop policy if exists "tasks_delete_own" on public.tasks;
create policy "tasks_delete_own" on public.tasks
    for delete to authenticated using ((select auth.uid()) = user_id);

revoke all on public.tasks from anon;
grant select, insert, update, delete on public.tasks to authenticated;
