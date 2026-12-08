create table public.program_sources(
    plan text not null,course text not null,module text not null,url text not null,academic_year text not null,
    hours int not null check(hours between 1 and 8760),requested boolean not null default true,
    fetched_at timestamptz,body text,sha256 text,notice text,primary key(plan,course,module),
    foreign key(plan,course,module) references public.program_targets
);
alter table public.program_sources enable row level security;
revoke all on public.program_sources from public,anon,authenticated;
create function public.program_source(p_plan text,p_course text,p_module text,p_url text,p_year text,p_hours int)
returns void language plpgsql security definer set search_path='' as $$
begin
    perform public.calendar_admin();
    if p_url !~ '^https://m39\.corsidistudio\.unina\.it/' or p_year !~ '^[0-9]{4}/[0-9]{2}$' then raise exception 'Fonte non valida'; end if;
    insert into public.program_sources(plan,course,module,url,academic_year,hours) values(p_plan,p_course,p_module,p_url,p_year,p_hours)
    on conflict(plan,course,module) do update set url=excluded.url,academic_year=excluded.academic_year,hours=excluded.hours,requested=true;
end $$;
create function public.program_previews() returns jsonb language plpgsql stable security definer set search_path='' as $$
begin
    perform public.calendar_admin();
    return coalesce((select jsonb_agg(to_jsonb(s) order by plan,course,module) from public.program_sources s),'[]'::jsonb);
end $$;
create function public.receive_program(p_plan text,p_course text,p_module text,p_url text,p_year text,p_body text,p_sha text,p_error text)
returns void language plpgsql security definer set search_path='' as $$
declare src public.program_sources; published public.program_history; note text;
begin
    perform public.calendar_admin();
    select * into strict src from public.program_sources where plan=p_plan and course=p_course and module=p_module for update;
    if src.url<>p_url or src.academic_year<>p_year then raise exception 'Configurazione cambiata'; end if;
    if p_error is not null or coalesce(trim(p_body),'')='' then
        update public.program_sources set notice=coalesce(p_error,'Documento vuoto'),requested=false,fetched_at=now()
        where plan=p_plan and course=p_course and module=p_module;
        return;
    end if;
    select * into published from public.program_history where plan=p_plan and course=p_course and module=p_module order by revision desc limit 1;
    note := case when found and src.body is distinct from p_body and published.body is distinct from src.body
        then 'Fonte cambiata su un dato corretto: confrontare prima di pubblicare' else 'Anteprima disponibile' end;
    update public.program_sources set body=p_body,sha256=p_sha,notice=note,fetched_at=now(),requested=false
    where plan=p_plan and course=p_course and module=p_module;
end $$;
revoke all on function public.program_source(text,text,text,text,text,int),public.program_previews(),
    public.receive_program(text,text,text,text,text,text,text,text) from public,anon;
grant execute on function public.program_source(text,text,text,text,text,int),public.program_previews(),
    public.receive_program(text,text,text,text,text,text,text,text) to authenticated,service_role;
