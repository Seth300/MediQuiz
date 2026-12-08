-- Apply after calendar.sql.
create table public.collection_windows(
    proof text primary key, closes_at timestamptz not null, open boolean not null,
    changed_by uuid not null, changed_at timestamptz not null default now()
);
create table public.contributions(
    receipt uuid primary key default gen_random_uuid(), author_id uuid not null,
    client_id uuid not null, plan text not null, course text not null, kind text not null check(kind in ('orale','scritto')),
    proof text, body text not null, options text[] not null, presumed text not null,
    received_at timestamptz not null default now(), status text not null default 'in revisione', edited_body text,
    unique(author_id,client_id)
);
create table public.editorial_records(
    id uuid primary key default gen_random_uuid(), kind text not null check(kind in ('orale','ricostruzione','quiz')),
    plan text not null, course text not null, proof text, parents uuid[] not null default '{}',
    source_record uuid references public.editorial_records, source_item text, receipt uuid unique references public.contributions,
    body text not null, partial boolean not null, options jsonb not null default '[]', solution text not null default '',
    retired boolean not null, revision bigint not null, author_id uuid not null, published_at timestamptz not null default now()
);
create unique index quiz_source_item on public.editorial_records(source_record,source_item);
create unique index reconstruction_per_proof on public.editorial_records(proof) where kind='ricostruzione';
create table public.editorial_audit(revision bigint primary key, record uuid, snapshot jsonb not null, author_id uuid not null, changed_at timestamptz not null default now());
alter table public.collection_windows enable row level security;
alter table public.contributions enable row level security;
alter table public.editorial_records enable row level security;
alter table public.editorial_audit enable row level security;
revoke all on public.collection_windows,public.contributions,public.editorial_records,public.editorial_audit from anon,authenticated;

create function public.set_collection(p_proof text,p_until timestamptz,p_open boolean) returns void
language plpgsql security definer set search_path='' as $$
declare latest public.date_history;
begin
    perform public.calendar_admin();
    perform 1 from public.catalog_version where singleton for update;
    select * into latest from public.date_history where proof=p_proof order by revision desc limit 1;
    if not found or latest.retired or latest.data->>'kind'<>'scritto' then raise exception 'Selezionare una prova scritta pubblicata'; end if;
    insert into public.collection_windows values(p_proof,p_until,p_open,auth.uid(),now())
    on conflict(proof) do update set closes_at=excluded.closes_at,open=excluded.open,changed_by=excluded.changed_by,changed_at=now();
end $$;

create function public.submit_contribution(p_client uuid,p_plan text,p_course text,p_kind text,p_proof text,p_body text,p_options text[],p_presumed text)
returns uuid language plpgsql security definer set search_path='' as $$
declare owner uuid:=auth.uid(); existing uuid; latest public.date_history; slot public.collection_windows;
begin
    if owner is null then raise exception 'Accesso richiesto' using errcode='42501'; end if;
    perform pg_advisory_xact_lock(hashtextextended(owner::text||p_client::text,0));
    select receipt into existing from public.contributions where author_id=owner and client_id=p_client;
    if found then return existing; end if;
    if not exists(select 1 from public.program_targets where plan=p_plan and course=p_course)
        or length(trim(p_body)) not between 1 and 20000 or coalesce(cardinality(p_options),0)>20 then
        raise exception 'Contributo incompleto'; end if;
    if p_proof is not null then
        perform 1 from public.catalog_version where singleton for share;
        select * into latest from public.date_history where proof=p_proof order by revision desc limit 1;
        if not found or latest.retired or latest.data->>'plan'<>p_plan or latest.data->>'course'<>p_course
        then raise exception 'Prova non disponibile'; end if;
    end if;
    if p_kind='scritto' then
        select * into slot from public.collection_windows where proof=p_proof for share;
        if not found or not slot.open or slot.closes_at<=clock_timestamp() or latest.data->>'kind'<>'scritto'
        then raise exception 'Finestra di raccolta chiusa'; end if;
    end if;
    insert into public.contributions(author_id,client_id,plan,course,kind,proof,body,options,presumed)
    values(owner,p_client,p_plan,p_course,p_kind,p_proof,p_body,p_options,p_presumed) returning receipt into existing;
    return existing;
end $$;

create function public.moderation_queue() returns jsonb language plpgsql stable security definer set search_path='' as $$
begin
    perform public.calendar_admin();
    return jsonb_build_object('submissions',coalesce((select jsonb_agg(to_jsonb(c) order by received_at) from public.contributions c),'[]'::jsonb),
        'records',coalesce((select jsonb_agg(to_jsonb(r)) from public.editorial_records r),'[]'::jsonb));
end $$;

create function public.moderate(p_receipt uuid,p_body text,p_status text) returns void
language plpgsql security definer set search_path='' as $$
declare item public.contributions; rev bigint; record_id uuid; snapshot jsonb;
begin
    perform public.calendar_admin();
    if p_status not in ('approvato','rifiutato','ritirato') or length(trim(p_body))=0 then raise exception 'Esito non valido'; end if;
    update public.contributions set status=p_status,edited_body=p_body where receipt=p_receipt returning * into strict item;
    update public.catalog_version set revision=revision+1 where singleton returning revision into rev;
    if item.kind='orale' and (p_status='approvato' or exists(select 1 from public.editorial_records where receipt=p_receipt)) then
        insert into public.editorial_records(kind,plan,course,proof,receipt,body,partial,retired,revision,author_id)
        values('orale',item.plan,item.course,item.proof,p_receipt,p_body,false,p_status<>'approvato',rev,auth.uid())
        on conflict(receipt) do update set body=excluded.body,retired=excluded.retired,revision=rev,author_id=auth.uid(),published_at=now()
        returning id,to_jsonb(editorial_records) into record_id,snapshot;
    end if;
    insert into public.editorial_audit values(rev,record_id,jsonb_build_object('receipt',p_receipt,'status',p_status,'body',p_body,'record',snapshot),auth.uid(),now());
end $$;

create function public.reconstruct(p_receipts uuid[],p_body text,p_partial boolean,p_retired boolean) returns uuid
language plpgsql security definer set search_path='' as $$
declare rev bigint; item public.contributions; record_id uuid; snapshot jsonb;
begin
    perform public.calendar_admin();
    if coalesce(cardinality(p_receipts),0)=0 or length(trim(p_body))=0 then raise exception 'Indicare frammenti e testo'; end if;
    perform 1 from public.contributions where receipt=any(p_receipts) order by receipt for update;
    select * into strict item from public.contributions where receipt=p_receipts[1];
    if (select count(*) from public.contributions where receipt=any(p_receipts) and status='approvato'
        and kind='scritto' and proof=item.proof)<>cardinality(p_receipts) then raise exception 'Frammenti incompatibili'; end if;
    update public.catalog_version set revision=revision+1 where singleton returning revision into rev;
    insert into public.editorial_records(kind,plan,course,proof,parents,body,partial,retired,revision,author_id)
    values('ricostruzione',item.plan,item.course,item.proof,p_receipts,p_body,p_partial,p_retired,rev,auth.uid())
    on conflict(proof) where kind='ricostruzione' do update set parents=excluded.parents,body=excluded.body,
        partial=excluded.partial,retired=excluded.retired,revision=rev,author_id=auth.uid(),published_at=now()
    returning id,to_jsonb(editorial_records) into record_id,snapshot;
    insert into public.editorial_audit values(rev,record_id,snapshot,auth.uid(),now());
    return record_id;
end $$;

create function public.promote_quiz(p_source uuid,p_body text,p_options jsonb,p_solution text,p_verified boolean,p_retired boolean,p_item text default '1')
returns uuid language plpgsql security definer set search_path='' as $$
declare source public.editorial_records; rev bigint; record_id uuid; snapshot jsonb;
begin
    perform public.calendar_admin();
    select * into strict source from public.editorial_records where id=p_source and kind in ('orale','ricostruzione') for update;
    if coalesce(trim(p_item),'')='' or p_verified is not true or (source.retired and not p_retired) or length(trim(p_body))=0 or jsonb_array_length(p_options)<2
       or exists(select 1 from jsonb_array_elements(p_options) o where coalesce(o->>'id','')='' or coalesce(trim(o->>'label'),'')='')
       or exists(select 1 from jsonb_array_elements(p_options) o group by o->>'id' having count(*)>1)
       or exists(select 1 from jsonb_array_elements(p_options) o group by lower(trim(o->>'label')) having count(*)>1)
       or not exists(select 1 from jsonb_array_elements(p_options) o where o->>'id'=p_solution)
    then raise exception 'Verificare il quesito e una sola soluzione'; end if;
    update public.catalog_version set revision=revision+1 where singleton returning revision into rev;
    insert into public.editorial_records(kind,plan,course,proof,source_record,source_item,body,partial,options,solution,retired,revision,author_id)
    values('quiz',source.plan,source.course,source.proof,p_source,p_item,p_body,false,p_options,p_solution,p_retired,rev,auth.uid())
    on conflict(source_record,source_item) do update set body=excluded.body,options=excluded.options,solution=excluded.solution,
        retired=excluded.retired,revision=rev,author_id=auth.uid(),published_at=now()
    returning id,to_jsonb(editorial_records) into record_id,snapshot;
    insert into public.editorial_audit values(rev,record_id,snapshot,auth.uid(),now());
    return record_id;
end $$;

alter function public.catalog_changes(bigint) rename to calendar_changes_internal;
revoke all on function public.calendar_changes_internal(bigint) from public,anon,authenticated;
create function public.catalog_changes(since_revision bigint default -1) returns jsonb language sql stable security definer set search_path='' as $$
    with payload as (select public.calendar_changes_internal(since_revision) as p)
    select p || jsonb_build_object('records',coalesce((select jsonb_agg(jsonb_build_object('id',id,'kind',kind,'plan',plan,'course',course,
        'body',case when retired then '' else body end,'partial',partial,'options',case when retired then '[]'::jsonb else options end,
        'solution',case when retired then '' else solution end,'revision',revision,'retired',retired)) from public.editorial_records
        where (p->>'full')::boolean or revision>since_revision),'[]'::jsonb),
        'windows',coalesce((select jsonb_agg(jsonb_build_object('proof',w.proof,'until',w.closes_at)) from public.collection_windows w
        where w.open and w.closes_at>now()),'[]'::jsonb)) from payload
$$;
revoke all on function public.catalog_changes(bigint) from public;
grant execute on function public.catalog_changes(bigint) to anon,authenticated;
revoke all on function public.submit_contribution(uuid,text,text,text,text,text,text[],text),public.moderation_queue(),
    public.set_collection(text,timestamptz,boolean),public.moderate(uuid,text,text),public.reconstruct(uuid[],text,boolean,boolean),
    public.promote_quiz(uuid,text,jsonb,text,boolean,boolean,text) from public,anon;
grant execute on function public.submit_contribution(uuid,text,text,text,text,text,text[],text),public.moderation_queue(),
    public.set_collection(text,timestamptz,boolean),public.moderate(uuid,text,text),public.reconstruct(uuid[],text,boolean,boolean),
    public.promote_quiz(uuid,text,jsonb,text,boolean,boolean,text) to authenticated;
