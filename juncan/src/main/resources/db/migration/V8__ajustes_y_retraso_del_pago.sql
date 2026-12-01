-- Ajustes de la plataforma que el operador cambia desde el backoffice sin desplegar
-- (comisión, cancelación, retraso del pago al transportista y fórmula del precio). Si una clave
-- no tiene fila, vale el valor por defecto de application.properties.
create table platform_settings (
  key text primary key,
  value numeric(12, 2) not null,
  updated_by uuid references users(id),
  updated_at timestamptz not null default now()
);

-- Cuándo se transfiere al transportista: la entrega más el retraso configurado. Al intentarlo
-- (con éxito o no) vuelve a null; el reintento es del operador.
alter table payments add column release_after timestamptz;
create index payments_release_due_idx on payments (release_after) where release_after is not null;
