-- E9: las reservas se listan por empresa (como transportista o como cargador) y su historial
-- por reserva. bookings ya existe desde V1; aquí solo los índices de esas consultas.
create index bookings_carrier_idx on bookings (carrier_org_id, confirmed_at desc);
create index bookings_shipper_idx on bookings (shipper_org_id, confirmed_at desc);
create index booking_events_booking_idx on booking_events (booking_id, created_at);
