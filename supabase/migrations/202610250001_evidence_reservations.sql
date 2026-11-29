-- REVIEW ONLY. Do not apply until the user approves backend deployment.
begin;

create table public.buildtrack_evidence_uploads (
  path text primary key,
  project_id text not null,
  defect_id text not null,
  uploader_uid text not null,
  operation_id text not null,
  kind text not null check (kind in ('before','after')),
  size bigint not null check (size between 1 and 5000000),
  sha256 text not null check (sha256 ~ '^[a-f0-9]{64}$'),
  created_at timestamptz not null default now(),
  confirmed_at timestamptz,
  unique (defect_id, uploader_uid, kind, operation_id)
);
alter table public.buildtrack_evidence_uploads enable row level security;
revoke all on public.buildtrack_evidence_uploads from public, anon, authenticated;
grant select, insert, update on public.buildtrack_evidence_uploads to service_role;
-- Prevent any accidental mutation of a reserved identity, including by future service code.
create function public.buildtrack_keep_evidence_identity() returns trigger
language plpgsql set search_path = '' as $$
begin
  if (to_jsonb(new) - 'confirmed_at') is distinct from (to_jsonb(old) - 'confirmed_at') then
    raise exception 'Evidence reservations are immutable';
  end if;
  if old.confirmed_at is not null and new.confirmed_at is distinct from old.confirmed_at then
    raise exception 'Evidence confirmation cannot be changed or cleared';
  end if;
  return new;
end;
$$;
revoke all on function public.buildtrack_keep_evidence_identity() from public, anon, authenticated;

create trigger buildtrack_evidence_identity before update on public.buildtrack_evidence_uploads
for each row execute function public.buildtrack_keep_evidence_identity();

-- Configure defect-evidence separately in Supabase Storage settings:
-- private bucket, maximum 5000000 bytes, allowed MIME type image/jpeg.
-- No Storage-managed tables are changed by this migration.
commit;
