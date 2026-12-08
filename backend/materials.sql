create table public.material_history(
    revision bigint primary key, id text not null, plan text not null, course text not null, title text not null,
    version text not null,url text not null,sha256 text not null, size int not null,retired boolean not null,
    author_id uuid not null,published_at timestamptz not null default now()
);
create index material_latest on public.material_history(id,revision desc);
alter table public.material_history enable row level security;
revoke all on public.material_history from public,anon,authenticated;
create function public.publish_material(p_id text,p_plan text,p_course text,p_title text,p_version text,
    p_url text,p_sha text,p_size int,p_retired boolean,p_expected bigint) returns bigint
language plpgsql security definer set search_path='' as $$
declare rev bigint; prior public.material_history;
begin
    perform public.calendar_admin();
    if p_id !~ '^[a-z0-9][a-z0-9_-]{0,80}$' or trim(p_title)='' or trim(p_version)='' or p_url !~ '^https://[^/ ]+/'
       or not exists(select 1 from public.program_targets where plan=p_plan and course=p_course)
       or (p_sha<>'' and (p_sha !~ '^[a-f0-9]{64}$' or p_size not between 1 and 67108864))
       or (p_sha='' and p_size<>0) then raise exception 'Riferimento o download non valido'; end if;
    select revision into rev from public.catalog_version where singleton for update;
    if rev is distinct from p_expected then raise exception 'Ricaricare la revisione'; end if;
    select * into prior from public.material_history where id=p_id order by revision desc limit 1;
    if found and (prior.plan,prior.course)<>(p_plan,p_course) then raise exception 'Usare un nuovo ID per rimappare un materiale'; end if;
    rev:=rev+1;
    update public.catalog_version set revision=rev where singleton;
    insert into public.material_history values(rev,p_id,p_plan,p_course,p_title,p_version,p_url,p_sha,p_size,p_retired,auth.uid(),now());
    return rev;
end $$;
alter function public.catalog_changes(bigint) rename to contribution_changes_internal;
revoke all on function public.contribution_changes_internal(bigint) from public,anon,authenticated;
create function public.catalog_changes(since_revision bigint default -1) returns jsonb language sql stable security definer set search_path='' as $$
    with payload as (select public.contribution_changes_internal(since_revision) as p),
    latest as (select distinct on(id) m.* from public.material_history m,payload where (p->>'full')::boolean or revision>since_revision
        order by id,revision desc)
    select p || jsonb_build_object('materials',coalesce((select jsonb_agg(to_jsonb(l)-'author_id' order by revision) from latest l),'[]'::jsonb)) from payload
$$;
revoke all on function public.publish_material(text,text,text,text,text,text,text,int,boolean,bigint) from public,anon;
grant execute on function public.publish_material(text,text,text,text,text,text,text,int,boolean,bigint) to authenticated;
revoke all on function public.catalog_changes(bigint) from public;
grant execute on function public.catalog_changes(bigint) to anon,authenticated;
