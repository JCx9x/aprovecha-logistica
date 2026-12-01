create table driver_invitations (
  id uuid primary key default gen_random_uuid(),
  org_id uuid not null references organizations(id) on delete cascade,
  invited_email text,
  token_hash text not null unique,
  expires_at timestamptz not null,
  created_by uuid not null references users(id),
  accepted_by uuid references users(id),
  accepted_at timestamptz,
  revoked_at timestamptz,
  created_at timestamptz not null default now()
);
create index driver_invitations_org_idx on driver_invitations (org_id, created_at desc);
