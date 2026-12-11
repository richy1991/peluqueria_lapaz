create table if not exists public.legal_acceptances (
  user_id uuid not null references auth.users(id) on delete cascade,
  document_version text not null,
  accepted_at timestamptz not null,
  platform text not null check (platform in ('android', 'web')),
  primary key (user_id, document_version)
);

alter table public.legal_acceptances enable row level security;

revoke all on table public.legal_acceptances from anon, authenticated;
grant select, insert on table public.legal_acceptances to authenticated;

create policy "Users can read their own legal acceptances"
  on public.legal_acceptances
  for select
  to authenticated
  using (auth.uid() = user_id);

create policy "Users can record their own legal acceptance"
  on public.legal_acceptances
  for insert
  to authenticated
  with check (auth.uid() = user_id);
