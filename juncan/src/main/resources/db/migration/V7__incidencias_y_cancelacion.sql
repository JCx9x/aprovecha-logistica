-- E11-4: incidencias que retienen la transferencia al transportista hasta que el operador las
-- resuelve. E9-4: cancelación de reservas con política de reembolso. Ver docs/pagos.md.

-- ---------- Incidencias ----------
-- La tabla viene de V1 y todavía no tiene filas: se pueden añadir columnas obligatorias.
alter table incidents
  add column opened_by_org_id uuid not null references organizations(id),
  add column created_at       timestamptz not null default now(),
  add column resolved_by      uuid references users(id),
  -- Decisión del operador sobre el pago: 'release' (sigue el cobro normal del transportista)
  -- o 'refund' (se reembolsa al cargador el importe completo).
  add column outcome          text;

alter table incidents
  add constraint incidents_kind_ck check (kind in ('delay','damage','missing','no_show','other')),
  add constraint incidents_outcome_ck check (outcome in ('release','refund')),
  add constraint incidents_resolution_ck check ((resolved_at is null) = (outcome is null));

create index incidents_booking_idx on incidents (booking_id, created_at);
create index incidents_open_idx on incidents (created_at) where resolved_at is null;

-- ---------- Cancelación de reservas ----------
alter table bookings
  add column cancelled_at           timestamptz,
  add column cancelled_by_org_id    uuid references organizations(id),
  add column cancellation_reason    text,
  -- Penalización que se queda el transportista (cancelación tardía del cargador)
  add column cancellation_fee_cents int not null default 0 check (cancellation_fee_cents >= 0);

-- Una mercancía cuya reserva se cancela vuelve a estar abierta y se puede reservar en otro viaje:
-- la unicidad pasa a ser solo entre reservas no canceladas.
alter table bookings drop constraint bookings_shipment_id_key;
create unique index bookings_shipment_active_uq on bookings (shipment_id) where status <> 'cancelled';

-- ---------- Reembolsos ----------
alter table payments
  add column stripe_refund_id text unique,
  add column refunded_cents   int not null default 0 check (refunded_cents >= 0),
  add column refunded_at      timestamptz;
