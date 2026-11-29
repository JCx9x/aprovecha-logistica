-- E8-2: como mucho una oferta pendiente por coincidencia. El servicio ya lo comprueba con la
-- coincidencia bloqueada (SELECT ... FOR UPDATE); el índice es la última barrera.
create unique index offers_one_pending_per_match on offers (match_id) where status = 'pending';
create index offers_match_idx on offers (match_id, created_at);
