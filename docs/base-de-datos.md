# Base de datos

PostgreSQL 16 + PostGIS 3 (Amazon RDS en producción, `docker compose` o Testcontainers en
local). El esquema lo gestiona **Flyway**; Hibernate solo lo valida
(`spring.jpa.hibernate.ddl-auto=validate`).

El diseño del modelo (entidades, estados, capacidad por tramos, matching) está en
[producto/modelo-de-datos.md](producto/modelo-de-datos.md).

## Migraciones

- Ubicación: `juncan/src/main/resources/db/migration/`.
- Nombre: `V<n>__descripcion_en_snake_case.sql` (dos guiones bajos).
- **Una migración fusionada en `main` no se edita nunca.** Para corregir algo, crea `V<n+1>__…`.
- La primera migración (`V1`) parte de [producto/schema_borrador.sql](producto/schema_borrador.sql)
  (27 tablas, enums, índices GiST y la función `candidate_trips`). El borrador es material de
  referencia: **la fuente de verdad del esquema son las migraciones**.

La migración `V3__metadatos_verificacion_documentos.sql` añade a `verification_documents` el
nombre original, tipo MIME, tamaño, fecha de alta, fecha de revisión y motivo de rechazo. El
fichero no se guarda en PostgreSQL: `storage_path` apunta al adaptador de almacenamiento local o,
en el futuro, a S3.

La migración `V5__pagos_stripe_connect.sql` (cobro con Stripe, ver [pagos.md](pagos.md)) añade
`stripe_accounts` (cuenta Express de cada transportista y si ya puede cobrar), un índice único
`payments(booking_id)` (un pago por reserva), las columnas de la sesión de Checkout y
`failure_reason` en `payments`, y `stripe_webhook_events` (ids de webhooks ya procesados, para
que un reenvío de Stripe no se aplique dos veces). `organizations.stripe_account_id` y
`stripe_customer_id` quedan sin uso.

La migración `V7__incidencias_y_cancelacion.sql` (ver [pagos.md](pagos.md)) añade a `incidents`
la empresa que la abre, `created_at`, quién la resuelve y la decisión (`outcome`: `release` o
`refund`), con `check` sobre `kind` y `outcome`; a `bookings`, los datos de la cancelación y la
penalización (`cancellation_fee_cents`); y a `payments`, el reembolso (`stripe_refund_id`,
`refunded_cents`, `refunded_at`). Cambia la unicidad de `bookings.shipment_id` por un índice único
parcial (`where status <> 'cancelled'`): una mercancía cuya reserva se cancela se puede reservar
otra vez.

La migración `V9__chat_y_avisos.sql` (ver [avisos.md](avisos.md)) añade
`messages.sender_org_id` (empresa desde la que se escribe) y un índice por conversación;
`org_id`, `email_sent_at` y `push_sent_at` en `notifications`; `push_devices` (token de FCM de
cada móvil, único) y `notification_settings` (email y push por persona). `notifications` se lee y
escribe con `JdbcTemplate` porque su contenido va en `payload jsonb` (`title`, `body`, `link`).

La migración `V8__ajustes_y_retraso_del_pago.sql` crea `platform_settings` (clave, valor
`numeric(12,2)`, quién y cuándo lo cambió: los ajustes del operador, ver [api.md](api.md)) y añade
`payments.release_after` (cuándo toca transferir al transportista tras la entrega) con un índice
parcial para la tarea programada.

La migración `V10__pruebas_de_entrega_sin_conexion.sql` añade a `delivery_proofs`
`client_request_id` (identificador que genera la app; índice único parcial con `booking_id`,
para que un reenvío de una prueba guardada sin cobertura no la registre dos veces) y
`recorded_at` (cuándo la registró el conductor; las filas anteriores toman `created_at`).

La migración `V12__condiciones_legales.sql` (ver [api.md](api.md#condiciones-legales)) crea
`legal_documents` (versiones de las condiciones de uso y la política de privacidad, únicas por
`kind` y `version`; la vigente es la última publicada) con los textos provisionales, y
`legal_acceptances` (persona, versión, fecha, IP y navegador; sin borrado en cascada).

## Unidades y tipos

| Magnitud | Tipo | Unidad |
| --- | --- | --- |
| Distancia | `int` | metros (`_m`), salvo parámetros de usuario en km (`max_detour_km`) |
| Peso | `int` | kg (`_kg`) |
| Volumen | `numeric(6,2)` | m³ (`_m3`) |
| Dinero | `int` | céntimos de euro (`_cents`) |
| Tiempo | `timestamptz` | UTC; ventanas como `tstzrange` |
| Posición | `geography(Point, 4326)` | WGS84 (lon, lat) |
| Ruta | `geography(LineString, 4326)` | simplificada |

Identificadores: `uuid` con `gen_random_uuid()`. Nombres de tablas y columnas en inglés, en
plural y `snake_case`.

## Conceptos clave

- **Capacidad por tramos**: un viaje (`trips`) tiene paradas ordenadas (`trip_stops.seq`,
  numérico para poder insertar 1.5 entre 1 y 2). Las cargas a bordo (`trip_loads`) van de una
  parada de recogida a una de entrega. `trip_legs` guarda la capacidad libre de cada tramo y se
  **deriva** de paradas + cargas (la fuente de verdad son stops + loads).
- **Tramos (`trip_legs`)**: los regenera `TripCapacityService` en Java (no hay trigger, aunque
  el comentario de `V1` lo diga) en la misma transacción que cambia paradas o cargas.
- **Matching**: `candidate_trips(shipment, radio_m)` hace el prefiltro espacial (la ruta pasa
  cerca de recogida y entrega, en el orden correcto y en fecha). La consulta nativa
  `MatchRepository.findCandidates` añade los tramos afectados (comparando `ST_LineLocatePoint` de
  paradas, recogida y entrega), el desvío estimado y la capacidad mínima libre en esos tramos.
  Falta pedir el desvío real a Amazon Location para los mejores candidatos.
- **Reserva**: en el MVP, 1 envío = 1 reserva activa (`bookings.shipment_id` único entre las no
  canceladas).
- **GPS**: `location_pings` está particionada por mes; solo se registra dentro de una
  `tracking_session` con consentimiento y fecha de purga. Una tarea programada borra las
  posiciones al pasar el plazo y anota `tracking_sessions.purged_at` (V11).

## Rutas

Hasta integrar Amazon Location (E6-1), `trips.route` es la **línea recta que une las paradas** en
orden y `trip_legs.geom` el segmento entre cada par de paradas consecutivas. `route_length_m` lo
calcula PostGIS (`ST_Length` sobre `geography`, en metros). Sirve para el prefiltro de matching
pero infravalora la distancia real por carretera.

## Autorización

No hay RLS: el usuario de la aplicación no es propietario de las tablas y la autorización se
resuelve en los servicios de Spring (regla 4 de `AGENTS.md`).
