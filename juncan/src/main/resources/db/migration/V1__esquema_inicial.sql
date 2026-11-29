-- =====================================================================
-- Plataforma de aprovechamiento logístico · Esquema MVP (BORRADOR)
-- PostgreSQL 16 + PostGIS en Amazon RDS. Migraciones con Flyway.
-- No editar esta migración una vez aplicada en un entorno: los cambios van en V2, V3...
-- Unidades: distancias en metros, pesos en kg, volúmenes en m³,
-- importes en céntimos de euro (integer), tiempos en timestamptz.
-- =====================================================================
create extension if not exists postgis;
create extension if not exists btree_gist;

-- ---------- Enums ----------
create type org_kind        as enum ('carrier','shipper','both');
create type verification_st as enum ('pending','verified','rejected','expired');
create type member_role     as enum ('owner','dispatcher','driver','shipper_user');
create type vehicle_type    as enum ('curtainsider');          -- MVP: solo lona
create type goods_category  as enum ('general_palletised');    -- MVP: carga general
create type trip_status     as enum ('draft','published','in_progress','completed','cancelled');
create type stop_kind       as enum ('origin','pickup','dropoff','destination','own_stop');
create type load_source     as enum ('own','booking');
create type shipment_status as enum ('draft','open','matched','booked','delivered','expired','cancelled');
create type match_status    as enum ('suggested','contacted','negotiating','accepted','rejected','expired');
create type match_origin    as enum ('auto','manual');
create type offer_status    as enum ('pending','countered','accepted','rejected','expired','withdrawn');
create type booking_status  as enum ('confirmed','paid','picked_up','in_transit','delivered','closed','incident','cancelled');
create type payment_status  as enum ('pending','held','released','refunded','failed');
create type pallet_type     as enum ('euro','american','other');

-- ---------- Usuarios y empresas ----------
create table organizations (
  id               uuid primary key default gen_random_uuid(),
  kind             org_kind not null,
  legal_name       text not null,
  tax_id           text not null unique,              -- CIF/NIF
  country_code     char(2) not null default 'ES',
  transport_licence text,                             -- autorización de transporte (carrier)
  verification     verification_st not null default 'pending',
  stripe_account_id  text unique,                     -- Stripe Connect (carrier)
  stripe_customer_id text unique,                     -- cliente (shipper)
  created_at       timestamptz not null default now()
);

create table users (                                -- identidad en Amazon Cognito
  id          uuid primary key default gen_random_uuid(),
  cognito_sub text not null unique,                 -- claim "sub" del JWT de Cognito
  email       text not null unique,
  full_name   text not null,
  phone       text,
  locale      text not null default 'es',
  created_at  timestamptz not null default now()
);

create table memberships (
  user_id uuid references users(id) on delete cascade,
  org_id  uuid references organizations(id) on delete cascade,
  role    member_role not null,
  primary key (user_id, org_id)
);

create table verification_documents (
  id          uuid primary key default gen_random_uuid(),
  org_id      uuid references organizations(id) on delete cascade,
  user_id     uuid references users(id) on delete cascade,
  doc_type    text not null,           -- 'transport_licence','goods_insurance','tax_id','driver_id'
  storage_path text not null,          -- clave en S3 (bucket privado, cifrado)
  expires_on  date,
  status      verification_st not null default 'pending',
  reviewed_by uuid references users(id),
  check (org_id is not null or user_id is not null)
);

-- ---------- Vehículos ----------
create table vehicles (
  id                uuid primary key default gen_random_uuid(),
  org_id            uuid not null references organizations(id),
  plate             text not null,
  type              vehicle_type not null default 'curtainsider',
  inner_length_mm   int  not null default 13600,
  inner_width_mm    int  not null default 2450,
  inner_height_mm   int  not null default 2700,
  payload_kg        int  not null,
  pallet_positions  int  not null default 33,       -- europalé a nivel de suelo
  volume_m3         numeric(6,2) not null,
  active            boolean not null default true,
  unique (org_id, plate)
);

create table saved_routes (                         -- rutas habituales
  id          uuid primary key default gen_random_uuid(),
  org_id      uuid not null references organizations(id) on delete cascade,
  name        text not null,
  origin      geography(Point, 4326) not null,
  destination geography(Point, 4326) not null,
  stops       jsonb not null default '[]',
  vehicle_id  uuid references vehicles(id)
);

-- ---------- Viajes ----------
create table trips (
  id                uuid primary key default gen_random_uuid(),
  org_id            uuid not null references organizations(id),
  vehicle_id        uuid not null references vehicles(id),
  driver_id         uuid references users(id),
  status            trip_status not null default 'draft',
  departure_at      timestamptz not null,
  departure_flex_min int not null default 0,        -- flexibilidad horaria
  max_detour_km     int not null default 30,
  max_detour_min    int not null default 45,
  route             geography(LineString, 4326),    -- ruta HERE simplificada
  route_length_m    int,
  price_floor_cents int,                            -- mínimo que acepta (opcional)
  created_at        timestamptz not null default now()
);
create index trips_route_gix  on trips using gist (route);
create index trips_status_idx on trips (status, departure_at);

create table trip_stops (
  id            uuid primary key default gen_random_uuid(),
  trip_id       uuid not null references trips(id) on delete cascade,
  seq           numeric not null,                   -- permite insertar 1.5 entre 1 y 2
  kind          stop_kind not null,
  location      geography(Point, 4326) not null,
  address       text not null,
  window_start  timestamptz,
  window_end    timestamptz,
  arrived_at    timestamptz,
  departed_at   timestamptz,
  unique (trip_id, seq)
);
create index trip_stops_loc_gix on trip_stops using gist (location);

-- Carga a bordo entre dos paradas (propia o de una reserva)
create table trip_loads (
  id               uuid primary key default gen_random_uuid(),
  trip_id          uuid not null references trips(id) on delete cascade,
  source           load_source not null,
  booking_id       uuid unique,                      -- FK añadida tras crear bookings
  pickup_stop_id   uuid not null references trip_stops(id),
  dropoff_stop_id  uuid not null references trip_stops(id),
  pallet_positions int not null check (pallet_positions >= 0),
  weight_kg        int not null check (weight_kg >= 0),
  volume_m3        numeric(6,2) not null check (volume_m3 >= 0),
  check ((source = 'booking') = (booking_id is not null))
);

-- Tramos derivados (los regenera un trigger; fuente de verdad = stops + loads)
create table trip_legs (
  trip_id          uuid not null references trips(id) on delete cascade,
  idx              int  not null,                    -- 0..n-2
  from_stop_id     uuid not null references trip_stops(id),
  to_stop_id       uuid not null references trip_stops(id),
  geom             geography(LineString, 4326),
  free_positions   int not null,
  free_weight_kg   int not null,
  free_volume_m3   numeric(6,2) not null,
  primary key (trip_id, idx)
);
create index trip_legs_geom_gix on trip_legs using gist (geom);

-- ---------- Mercancías ----------
create table shipments (
  id                    uuid primary key default gen_random_uuid(),
  org_id                uuid not null references organizations(id),
  created_by            uuid not null references users(id),
  status                shipment_status not null default 'draft',
  category              goods_category not null default 'general_palletised',
  pickup_location       geography(Point, 4326) not null,
  pickup_address        text not null,
  pickup_window         tstzrange not null,
  dropoff_location      geography(Point, 4326) not null,
  dropoff_address       text not null,
  dropoff_window        tstzrange not null,
  total_positions       int not null,               -- calculado desde items
  total_weight_kg       int not null,
  total_volume_m3       numeric(6,2) not null,
  target_price_cents    int,                        -- precio orientativo del cargador
  notes                 text,
  created_at            timestamptz not null default now()
);
create index shipments_pickup_gix  on shipments using gist (pickup_location);
create index shipments_dropoff_gix on shipments using gist (dropoff_location);
create index shipments_window_gix  on shipments using gist (pickup_window);

create table shipment_items (
  id          uuid primary key default gen_random_uuid(),
  shipment_id uuid not null references shipments(id) on delete cascade,
  pallet      pallet_type not null default 'euro',
  quantity    int not null check (quantity > 0),
  length_mm   int not null,
  width_mm    int not null,
  height_mm   int not null,
  weight_kg   int not null,                          -- peso total de la línea
  stackable   boolean not null default false,
  fragile     boolean not null default false
);

-- ---------- Matching, precio y negociación ----------
create table matches (
  id                uuid primary key default gen_random_uuid(),
  trip_id           uuid not null references trips(id) on delete cascade,
  shipment_id       uuid not null references shipments(id) on delete cascade,
  origin            match_origin not null default 'auto',
  status            match_status not null default 'suggested',
  from_leg_idx      int not null,
  to_leg_idx        int not null,
  detour_m          int,
  detour_s          int,
  score             numeric(5,2),
  created_by        uuid references users(id),     -- operador si es manual
  created_at        timestamptz not null default now(),
  unique (trip_id, shipment_id)
);

create table price_estimates (
  id                 uuid primary key default gen_random_uuid(),
  match_id           uuid not null references matches(id) on delete cascade,
  formula_version    text not null,
  extra_km           numeric(7,1),
  extra_min          int,
  tolls_cents        int,
  handling_cents     int,
  space_share        numeric(5,4),                   -- fracción del tráiler ocupada
  weight_share       numeric(5,4),
  recommended_cents  int not null,
  dedicated_ref_cents int,                           -- solo si hay dato fiable
  inputs             jsonb not null default '{}',    -- trazabilidad completa
  created_at         timestamptz not null default now()
);

create table offers (
  id            uuid primary key default gen_random_uuid(),
  match_id      uuid not null references matches(id) on delete cascade,
  made_by_org   uuid not null references organizations(id),
  made_by_user  uuid not null references users(id),
  amount_cents  int not null check (amount_cents > 0),
  conditions    text,
  status        offer_status not null default 'pending',
  expires_at    timestamptz not null,
  created_at    timestamptz not null default now()
);

-- ---------- Reserva y operación ----------
create table bookings (
  id                 uuid primary key default gen_random_uuid(),
  match_id           uuid not null unique references matches(id),
  offer_id           uuid not null unique references offers(id),
  trip_id            uuid not null references trips(id),
  shipment_id        uuid not null unique references shipments(id),  -- MVP: 1 envío = 1 reserva
  carrier_org_id     uuid not null references organizations(id),
  shipper_org_id     uuid not null references organizations(id),
  price_cents        int not null,
  platform_fee_cents int not null,
  status             booking_status not null default 'confirmed',
  terms_version      text not null,                  -- condiciones aceptadas
  confirmed_at       timestamptz not null default now()
);
alter table trip_loads add constraint trip_loads_booking_fk
  foreign key (booking_id) references bookings(id);

create table booking_events (
  id          bigint generated always as identity primary key,
  booking_id  uuid not null references bookings(id) on delete cascade,
  from_status booking_status,
  to_status   booking_status not null,
  actor_id    uuid references users(id),
  location    geography(Point, 4326),
  note        text,
  created_at  timestamptz not null default now()
);

create table delivery_proofs (
  id            uuid primary key default gen_random_uuid(),
  booking_id    uuid not null references bookings(id) on delete cascade,
  stage         text not null check (stage in ('pickup','dropoff')),
  receiver_name text,
  signature_path text,
  photo_paths   text[] not null default '{}',
  remarks       text,                                -- reservas en la entrega
  location      geography(Point, 4326),
  created_at    timestamptz not null default now()
);

create table incidents (
  id           uuid primary key default gen_random_uuid(),
  booking_id   uuid not null references bookings(id) on delete cascade,
  opened_by    uuid not null references users(id),
  kind         text not null,          -- 'delay','damage','missing','no_show','other'
  description  text not null,
  attachments  text[] not null default '{}',
  blocks_payout boolean not null default true,
  resolved_at  timestamptz,
  resolution   text
);

-- ---------- Pagos (Stripe Connect) ----------
create table payments (
  id                     uuid primary key default gen_random_uuid(),
  booking_id             uuid not null references bookings(id),
  stripe_payment_intent  text unique,
  stripe_transfer_id     text unique,
  amount_cents           int not null,
  fee_cents              int not null,
  status                 payment_status not null default 'pending',
  held_at                timestamptz,
  released_at            timestamptz,
  created_at             timestamptz not null default now()
);

-- ---------- GPS acotado a la operación ----------
create table tracking_sessions (
  id           uuid primary key default gen_random_uuid(),
  trip_id      uuid not null references trips(id),
  booking_id   uuid references bookings(id),       -- operación que justifica el seguimiento
  driver_id    uuid not null references users(id),
  consent_at   timestamptz not null,
  started_at   timestamptz not null,
  ended_at     timestamptz,
  purge_after  timestamptz not null                 -- retención definida
);

create table location_pings (
  session_id  uuid not null references tracking_sessions(id) on delete cascade,
  recorded_at timestamptz not null,
  position    geography(Point, 4326) not null,
  speed_kmh   numeric(5,1),
  accuracy_m  numeric(6,1),
  primary key (session_id, recorded_at)
) partition by range (recorded_at);                 -- particiones mensuales
-- Partición por defecto para que los inserts no fallen hasta crear las mensuales.
create table location_pings_default partition of location_pings default;

-- ---------- Chat ----------
create table conversations (
  id         uuid primary key default gen_random_uuid(),
  match_id   uuid not null unique references matches(id) on delete cascade,
  created_at timestamptz not null default now()
);
create table messages (
  id              bigint generated always as identity primary key,
  conversation_id uuid not null references conversations(id) on delete cascade,
  sender_id       uuid not null references users(id),
  body            text,
  attachment_path text,
  read_at         timestamptz,
  created_at      timestamptz not null default now()
);

-- ---------- Transversal ----------
create table reviews (
  booking_id  uuid references bookings(id),
  author_org  uuid references organizations(id),
  target_org  uuid references organizations(id),
  score       smallint not null check (score between 1 and 5),
  comment     text,
  primary key (booking_id, author_org)
);
create table notifications (
  id         bigint generated always as identity primary key,
  user_id    uuid not null references users(id),
  kind       text not null,
  payload    jsonb not null,
  read_at    timestamptz,
  created_at timestamptz not null default now()
);
create table audit_log (
  id         bigint generated always as identity primary key,
  actor_id   uuid,
  action     text not null,
  entity     text not null,
  entity_id  uuid,
  data       jsonb,
  created_at timestamptz not null default now()
);

-- =====================================================================
-- Prefiltro de matching (esqueleto). Parámetros: envío y radio en metros.
-- =====================================================================
create or replace function candidate_trips(p_shipment uuid, p_radius_m int default 30000)
returns table (trip_id uuid, pickup_frac float8, dropoff_frac float8)
language sql stable as $$
  select t.id,
         ST_LineLocatePoint(t.route::geometry, s.pickup_location::geometry),
         ST_LineLocatePoint(t.route::geometry, s.dropoff_location::geometry)
  from shipments s
  join trips t on t.status in ('published','in_progress')
  where s.id = p_shipment
    and ST_DWithin(t.route, s.pickup_location,  p_radius_m)
    and ST_DWithin(t.route, s.dropoff_location, p_radius_m)
    and ST_LineLocatePoint(t.route::geometry, s.pickup_location::geometry)
      < ST_LineLocatePoint(t.route::geometry, s.dropoff_location::geometry)
    and t.departure_at - make_interval(mins => t.departure_flex_min) <= upper(s.pickup_window)
$$;
-- Paso siguiente (en el servicio Java de matching): para cada candidato, comprobar
-- min(free_*) en los trip_legs entre las fracciones y pedir a HERE el desvío real.

-- Autorización: se resuelve en la capa de servicio (Spring Security).
-- Regla: una empresa ve sus filas; la contraparte ve viaje/mercancía solo vía
-- matches y bookings compartidos; location_pings solo para el cargador con
-- booking activo en esa sesión. El usuario de la app no es propietario de tablas.
