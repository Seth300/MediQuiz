-- Apply as the database owner on Supabase. Membership is assigned by the owner.
create table public.catalog_admins (user_id uuid primary key references auth.users);
create table public.program_targets (
    plan text not null, course text not null, module text not null,
    primary key(plan, course, module)
);
create table public.catalog_version (singleton boolean primary key check(singleton), revision bigint not null);
insert into public.catalog_version values (true,0);
create table public.program_history (
    revision bigint primary key, plan text not null, course text not null, module text not null,
    body text not null, source text not null, academic_year text not null,
    retired boolean not null, author_id uuid not null, published_at timestamptz not null default now(),
    foreign key(plan,course,module) references public.program_targets
);
alter table public.catalog_admins enable row level security;
alter table public.program_targets enable row level security;
alter table public.catalog_version enable row level security;
alter table public.program_history enable row level security;
revoke all on public.catalog_admins,public.program_targets,public.catalog_version,public.program_history from anon,authenticated;

create function public.publish_program(p_plan text,p_course text,p_module text,p_body text,
    p_source text,p_academic_year text,p_retired boolean,p_expected bigint)
returns bigint language plpgsql security definer set search_path = '' as $$
declare current_revision bigint;
begin
    if not exists(select 1 from public.catalog_admins where user_id=auth.uid()) then
        raise exception 'Ruolo amministratore richiesto' using errcode='42501';
    end if;
    if not p_retired and (length(trim(p_body)) not between 1 and 200000
       or p_source !~ '^https://[^/ ]+/' or p_academic_year !~ '^[0-9]{4}/[0-9]{2,4}$') then
        raise exception 'Verificare testo, fonte HTTPS e anno accademico';
    end if;
    select revision into current_revision from public.catalog_version where singleton for update;
    if current_revision is distinct from p_expected then raise exception 'Revisione superata: ricaricare il dato'; end if;
    current_revision := current_revision + 1;
    insert into public.program_history(revision,plan,course,module,body,source,academic_year,retired,author_id)
    values(current_revision,p_plan,p_course,p_module,p_body,p_source,p_academic_year,p_retired,auth.uid());
    update public.catalog_version set revision=current_revision where singleton;
    return current_revision;
end $$;

create function public.catalog_changes(since_revision bigint default -1)
returns jsonb language sql stable security definer set search_path='' as $$
    with version as (select revision, since_revision < 0 or since_revision > revision as full_snapshot
        from public.catalog_version where singleton),
    latest as (select distinct on(h.plan,h.course,h.module) h.*
        from public.program_history h,version v where v.full_snapshot or h.revision>since_revision
        order by h.plan,h.course,h.module,h.revision desc)
    select jsonb_build_object('revision',v.revision,'base',since_revision,'full',v.full_snapshot,
        'changes',coalesce((select jsonb_agg(jsonb_build_object(
            'plan',plan,'course',course,'module',module,'body',case when retired then '' else body end,
            'source',source,'year',academic_year,'retired',retired,'published',published_at)
            order by revision) from latest),'[]'::jsonb)) from version v
$$;
revoke all on function public.publish_program(text,text,text,text,text,text,boolean,bigint) from public,anon;
grant execute on function public.publish_program(text,text,text,text,text,text,boolean,bigint) to authenticated;
revoke all on function public.catalog_changes(bigint) from public;
grant execute on function public.catalog_changes(bigint) to anon,authenticated;
