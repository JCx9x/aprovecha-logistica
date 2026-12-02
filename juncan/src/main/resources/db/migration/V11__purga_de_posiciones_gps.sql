-- Purga automática de las posiciones GPS (E11-1): se borran las de location_pings y la sesión se
-- queda como registro del consentimiento, marcada con la fecha de la purga.
alter table tracking_sessions add column purged_at timestamptz;
create index tracking_sessions_pending_purge_idx on tracking_sessions (ended_at)
  where purged_at is null and ended_at is not null;
