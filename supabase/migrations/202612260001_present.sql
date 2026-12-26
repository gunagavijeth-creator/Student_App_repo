-- One school per Supabase project. Only a trusted operator provisions staff.
begin;
create schema if not exists present_private;
revoke all on schema present_private from public, anon;
grant usage on schema present_private to authenticated;

create table public.staff (
    id uuid primary key references auth.users(id) on delete cascade,
    display_name text not null check (length(btrim(display_name)) between 1 and 80),
    role text not null default 'teacher' check (role in ('teacher','admin')),
    active boolean not null default true
);
create table public.students (
    id uuid primary key default gen_random_uuid(),
    owner_id uuid not null default auth.uid() references public.staff(id),
    name text not null check (length(btrim(name)) between 1 and 100),
    class_name text not null check (length(btrim(class_name)) between 1 and 40),
    roll text not null check (length(btrim(roll)) between 1 and 30),
    flagged boolean not null default false,
    unique (owner_id, class_name, roll)
);
create table public.attendance (
    student_id uuid not null references public.students(id),
    day date not null check (day <= (now() at time zone 'Asia/Kolkata')::date),
    mark text not null check (mark in ('PRESENT','ABSENT','EXCUSED')),
    primary key (student_id, day)
);
create table public.follow_ups (
    id uuid primary key default gen_random_uuid(),
    student_id uuid not null references public.students(id),
    method text not null check (method in ('Phone call','Meeting','Home visit','Other')),
    note text not null check (length(btrim(note)) between 1 and 1500),
    logged date not null default (now() at time zone 'Asia/Kolkata')::date,
    due date not null,
    closed date,
    check (closed is null or closed >= logged)
);
create index follow_up_queue on public.follow_ups(student_id, due) where closed is null;

alter table public.staff enable row level security;
alter table public.students enable row level security;
alter table public.attendance enable row level security;
alter table public.follow_ups enable row level security;
revoke all on public.staff, public.students, public.attendance, public.follow_ups
    from public, anon, authenticated;
grant select on public.staff, public.students, public.attendance, public.follow_ups to authenticated;
grant insert(id, name, class_name, roll, flagged), update(name, class_name, roll, flagged)
    on public.students to authenticated;
grant insert, update on public.attendance to authenticated;
grant insert(id, student_id, method, note, due), update(closed) on public.follow_ups to authenticated;

create policy own_profile on public.staff for select to authenticated
    using (id = (select auth.uid()) and active);

-- SECURITY INVOKER makes the staff policy authoritative, including immediate revocation.
create function present_private.can_access(teacher uuid) returns boolean
language sql stable security invoker set search_path = '' as $$
    select exists (select from public.staff
                   where active and id = auth.uid() and (role = 'admin' or id = teacher))
$$;
revoke execute on function present_private.can_access(uuid) from public, anon;
grant execute on function present_private.can_access(uuid) to authenticated;

create policy visible_roster on public.students for select to authenticated
    using (present_private.can_access(owner_id));
create policy add_own on public.students for insert to authenticated
    with check (owner_id = (select auth.uid()) and present_private.can_access(owner_id));
create policy edit_visible on public.students for update to authenticated
    using (present_private.can_access(owner_id)) with check (present_private.can_access(owner_id));

-- Subqueries inherit the student policy. No DELETE privileges are granted.
create policy visible_marks on public.attendance for all to authenticated
    using (exists (select from public.students s where s.id = student_id))
    with check (exists (select from public.students s where s.id = student_id));
create policy visible_notes on public.follow_ups for all to authenticated
    using (exists (select from public.students s where s.id = student_id))
    with check (exists (select from public.students s where s.id = student_id));
commit;
