-- Apply after schema.sql and targets.sql.
create table public.calendar_config(
    singleton boolean primary key check(singleton), index_url text not null,
    academic_year text not null, interval_hours integer not null check(interval_hours between 1 and 8760),
    requested boolean not null default true, fetched_at timestamptz
);
insert into public.calendar_config(singleton,index_url,academic_year,interval_hours)
values(true,'https://m39.corsidistudio.unina.it/?p=4396','2026/27',24);
create table public.date_history(
    revision bigint primary key, proof text not null, data jsonb not null, retired boolean not null,
    manual boolean not null, author_id uuid, published_at timestamptz not null default now()
);
create index date_history_identity on public.date_history(proof, revision desc);
create table public.date_imports(proof text primary key, data jsonb not null);
create table public.calendar_review(
    identity text primary key, reason text not null, candidate jsonb not null, seen_at timestamptz not null default now()
);
alter table public.calendar_config enable row level security;
alter table public.date_history enable row level security;
alter table public.date_imports enable row level security;
alter table public.calendar_review enable row level security;
revoke all on public.calendar_config,public.date_history,public.date_imports,public.calendar_review from anon,authenticated;

create function public.calendar_admin() returns void language plpgsql security definer set search_path='' as $$
begin
    if coalesce(auth.role(),'') <> 'service_role' and not exists(
        select 1 from public.catalog_admins where user_id=auth.uid()
    ) then raise exception 'Ruolo amministratore richiesto' using errcode='42501'; end if;
end $$;

create function public.calendar_settings(p_url text,p_year text,p_hours int)
returns void language plpgsql security definer set search_path='' as $$
begin
    perform public.calendar_admin();
    if p_url !~ '^https://m39\.corsidistudio\.unina\.it/' or p_year !~ '^[0-9]{4}/[0-9]{2}$'
    then raise exception 'Indice o anno non valido'; end if;
    update public.calendar_config set index_url=p_url, academic_year=p_year,interval_hours=p_hours,requested=true where singleton;
end $$;

create function public.calendar_dashboard() returns jsonb language plpgsql stable security definer set search_path='' as $$
begin
    perform public.calendar_admin();
    return jsonb_build_object('config',(select to_jsonb(c) from public.calendar_config c where singleton),
        'review',coalesce((select jsonb_agg(to_jsonb(r) order by r.identity) from public.calendar_review r),'[]'::jsonb));
end $$;

create function public.write_exam_date(p_data jsonb,p_retired boolean,p_manual boolean) returns bigint
language plpgsql security definer set search_path='' as $$
declare rev bigint;
begin
    if not exists(select 1 from public.program_targets where plan=p_data->>'plan' and course=p_data->>'course')
       or coalesce(p_data->>'proof','')='' or coalesce(p_data->>'session','')=''
       or coalesce(p_data->>'kind','') not in ('scritto','orale','non specificato')
       or (p_data->>'number')::int < 1 or p_data->>'number' is null
       or (p_data->>'date')::date is null or coalesce(p_data->>'source','') !~ '^https://' then
        raise exception 'Prova incompleta o insegnamento sconosciuto';
    end if;
    update public.catalog_version set revision=revision+1 where singleton returning revision into rev;
    insert into public.date_history values(rev,p_data->>'proof',p_data,p_retired,p_manual,auth.uid(),now());
    return rev;
end $$;
revoke all on function public.write_exam_date(jsonb,boolean,boolean) from public,anon,authenticated;

create function public.review_date(p_data jsonb,p_retired boolean,p_expected bigint) returns bigint
language plpgsql security definer set search_path='' as $$
declare rev bigint;
begin
    perform public.calendar_admin();
    select revision into rev from public.catalog_version where singleton for update;
    if rev is distinct from p_expected then raise exception 'Ricaricare la revisione'; end if;
    rev := public.write_exam_date(p_data,p_retired,true);
    delete from public.calendar_review where identity=p_data->>'proof';
    return rev;
end $$;

create function public.receive_calendar(p_url text,p_year text,p_rows jsonb,p_issues jsonb)
returns void language plpgsql security definer set search_path='' as $$
declare item jsonb; old_data jsonb; previous_manual boolean; issue text; row_key text;
begin
    perform public.calendar_admin();
    perform 1 from public.calendar_config where singleton and index_url=p_url and academic_year=p_year for update;
    if not found then raise exception 'Configurazione cambiata'; end if;
    perform 1 from public.catalog_version where singleton for update;
    if jsonb_array_length(p_rows)=0 and jsonb_array_length(p_issues)=0 then raise exception 'Importazione vuota'; end if;
    if exists(select 1 from jsonb_array_elements(p_rows) r group by r->>'proof' having count(*)>1)
    then raise exception 'Identità ambigua'; end if;
    for item in select value from jsonb_array_elements(p_rows) loop
        row_key := item->>'proof';
        select data into old_data from public.date_imports where proof=row_key;
        if old_data is not distinct from item then continue; end if;
        select manual into previous_manual from public.date_history where proof=row_key order by revision desc limit 1;
        insert into public.date_imports values(row_key,item) on conflict(proof) do update set data=excluded.data;
        if previous_manual is true then
            insert into public.calendar_review values(row_key,'Conflitto con correzione manuale',item,now())
            on conflict(identity) do update set reason=excluded.reason,candidate=excluded.candidate,seen_at=now();
        else
            perform public.write_exam_date(item,false,false);
        end if;
    end loop;
    for row_key,item in select proof,data from public.date_imports d where not exists(
        select 1 from jsonb_array_elements(p_rows) x where x->>'proof'=d.proof) loop
        insert into public.calendar_review values(row_key,'Prova assente dal nuovo prospetto',item,now())
        on conflict(identity) do update set reason=excluded.reason,candidate=excluded.candidate,seen_at=now();
    end loop;
    for item in select value from jsonb_array_elements(p_issues) loop
        insert into public.calendar_review values(item->>'identity',item->>'reason',item,now())
        on conflict(identity) do update set reason=excluded.reason,candidate=excluded.candidate,seen_at=now();
    end loop;
    update public.calendar_config set fetched_at=now(),requested=false where singleton;
end $$;

alter function public.catalog_changes(bigint) rename to program_changes_internal;
revoke all on function public.program_changes_internal(bigint) from public,authenticated,anon;
create function public.catalog_changes(since_revision bigint default -1) returns jsonb
language sql stable security definer set search_path='' as $$
    with payload as (select public.program_changes_internal(since_revision) as p),
    latest as (select distinct on(h.proof) h.* from public.date_history h,payload
        where (p->>'full')::boolean or h.revision>since_revision order by h.proof,h.revision desc)
    select p || jsonb_build_object('dates',coalesce((select jsonb_agg(data || jsonb_build_object('retired',retired)
        order by revision) from latest),'[]'::jsonb)) from payload
$$;
revoke all on function public.catalog_changes(bigint) from public;
grant execute on function public.catalog_changes(bigint) to anon,authenticated;
revoke all on function public.calendar_admin(),public.calendar_settings(text,text,int),public.calendar_dashboard(),
    public.review_date(jsonb,boolean,bigint),public.receive_calendar(text,text,jsonb,jsonb) from public,anon;
grant execute on function public.calendar_admin(),public.calendar_settings(text,text,int),public.calendar_dashboard(),
    public.review_date(jsonb,boolean,bigint),public.receive_calendar(text,text,jsonb,jsonb) to authenticated,service_role;
