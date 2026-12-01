-- E10-1 · Chat entre cargador y transportista de una coincidencia, y E10-2 · avisos por email y push.

-- ---------- Chat ----------
-- Empresa desde la que escribe el remitente: un usuario puede ser miembro de las dos partes, y
-- es la empresa (no la persona) la que decide de qué lado de la conversación sale el mensaje.
alter table messages add column sender_org_id uuid not null references organizations(id);
create index messages_conversation_idx on messages (conversation_id, id);

-- ---------- Avisos ----------
-- Cada aviso a una persona (bandeja dentro de la plataforma) y su envío por email y push.
alter table notifications
  add column org_id        uuid references organizations(id),
  add column email_sent_at timestamptz,
  add column push_sent_at  timestamptz;
create index notifications_user_idx on notifications (user_id, id desc);

-- Dispositivos de la app móvil que reciben push (token de FCM; en iOS, el que da Firebase).
create table push_devices (
  id           uuid primary key default gen_random_uuid(),
  user_id      uuid not null references users(id) on delete cascade,
  token        text not null unique,
  platform     text not null check (platform in ('android', 'ios', 'web')),
  created_at   timestamptz not null default now(),
  last_seen_at timestamptz not null default now()
);
create index push_devices_user_idx on push_devices (user_id);

-- Preferencias de cada persona; sin fila, recibe todo.
create table notification_settings (
  user_id       uuid primary key references users(id) on delete cascade,
  email_enabled boolean not null default true,
  push_enabled  boolean not null default true,
  updated_at    timestamptz not null default now()
);
