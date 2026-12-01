-- E9-1, E9-2: cobro con Stripe Connect (cuentas Express y cargos y transferencias separados).
-- Ver docs/pagos.md. La plataforma no custodia fondos: el pago lo retiene Stripe hasta la entrega.

-- Cuenta Express del transportista y su estado, que mantiene el webhook account.updated.
-- Tabla propia del módulo payments (en lugar de organizations.stripe_account_id) para no mezclar
-- el estado de Stripe con los datos de la empresa.
create table stripe_accounts (
  org_id             uuid primary key references organizations(id) on delete cascade,
  stripe_account_id  text not null unique,
  details_submitted  boolean not null default false,
  transfers_active   boolean not null default false,
  payouts_enabled    boolean not null default false,
  created_at         timestamptz not null default now(),
  updated_at         timestamptz not null default now()
);

comment on column organizations.stripe_account_id is
  'Sin uso: la cuenta de Stripe Connect del transportista está en stripe_accounts (V5)';

-- MVP: un pago por reserva. La sesión de Stripe Checkout se reutiliza mientras no caduque.
create unique index payments_booking_uq on payments (booking_id);
alter table payments
  add column stripe_checkout_session text unique,
  add column checkout_url            text,
  add column checkout_expires_at     timestamptz,
  add column failure_reason          text,
  add column updated_at              timestamptz not null default now();

-- Webhooks ya procesados: Stripe reintenta y puede repetir un evento (idempotencia).
create table stripe_webhook_events (
  id          text primary key,
  type        text not null,
  received_at timestamptz not null default now()
);
