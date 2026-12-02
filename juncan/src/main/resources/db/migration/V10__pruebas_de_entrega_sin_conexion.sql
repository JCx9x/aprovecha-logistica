-- E11-3 · Prueba de recogida o entrega registrada sin conexión desde la app del conductor.
-- La app guarda la prueba en el móvil y la envía al recuperar la cobertura, a veces más de una vez
-- (reintentos tras un corte a mitad de envío). Cada prueba lleva un identificador que genera la app
-- (`client_request_id`): si llega repetido para la misma reserva, no se registra otra vez.
-- `recorded_at` es cuándo la registró el conductor en el móvil (puede ser anterior a `created_at`,
-- que es cuándo llegó al servidor).
alter table delivery_proofs
  add column client_request_id uuid,
  add column recorded_at       timestamptz;

update delivery_proofs set recorded_at = created_at;
alter table delivery_proofs alter column recorded_at set not null;

create unique index delivery_proofs_client_request_idx
  on delivery_proofs (booking_id, client_request_id) where client_request_id is not null;
