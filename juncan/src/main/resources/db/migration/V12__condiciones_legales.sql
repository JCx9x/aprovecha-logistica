-- Condiciones legales versionadas y su aceptación expresa por cada persona (ver docs/api.md,
-- «Condiciones legales»). El texto lo publica el operador desde el backoffice sin desplegar: cada
-- publicación es una versión nueva y la vigente de cada tipo es la última publicada. Cuando cambia,
-- quien no haya aceptado la nueva tiene que volver a aceptarla antes de seguir usando la plataforma.
create table legal_documents (
  id           uuid primary key default gen_random_uuid(),
  kind         text not null check (kind in ('terms', 'privacy')),  -- condiciones de uso, privacidad
  version      text not null,
  title        text not null,
  body         text not null,                   -- texto plano; los párrafos se separan con una línea en blanco
  published_at timestamptz not null default now(),
  published_by uuid references users(id),       -- null en las versiones que crea una migración
  unique (kind, version)
);
create index legal_documents_current_idx on legal_documents (kind, published_at desc);

-- Prueba de la aceptación: quién, qué versión exacta, cuándo y desde dónde. No se borra en cascada
-- con el usuario: la retención la decide la validación legal.
create table legal_acceptances (
  user_id     uuid not null references users(id),
  document_id uuid not null references legal_documents(id),
  accepted_at timestamptz not null default now(),
  ip_address  text,
  user_agent  text,
  primary key (user_id, document_id)
);

-- Textos provisionales hasta que llegue la validación legal (E0-4). La versión de las condiciones
-- coincide con la que ya guardaban las reservas (bookings.terms_version).
insert into legal_documents (kind, version, title, body, published_at) values
('terms', 'borrador-2026-11', 'Condiciones generales de uso',
$$TEXTO PROVISIONAL. Este texto está pendiente de la validación legal y se sustituirá por la versión definitiva antes de operar con clientes reales.

1. Objeto. JunCan es una plataforma que pone en contacto a empresas transportistas que tienen capacidad libre en sus viajes con empresas cargadoras que necesitan mover mercancía paletizada.

2. Registro. Cada persona usuaria actúa en nombre de la empresa a la que pertenece y garantiza que los datos que facilita son ciertos.

3. Operaciones. El precio y las condiciones de cada operación se acuerdan entre las partes en la plataforma. La reserva guarda la versión de estas condiciones vigente al confirmarse.

4. Pagos, cancelaciones e incidencias. Se rigen por la política publicada en la plataforma en el momento de la reserva.

5. Cambios. Si estas condiciones cambian, se pedirá aceptar la nueva versión antes de seguir usando la plataforma.$$,
 '2026-11-01T00:00:00Z'),
('privacy', 'borrador-2026-11', 'Política de privacidad',
$$TEXTO PROVISIONAL. Este texto está pendiente de la validación legal y se sustituirá por la versión definitiva antes de operar con clientes reales.

1. Responsable. El responsable del tratamiento se indicará en la versión definitiva.

2. Datos que tratamos. Datos de contacto de las personas usuarias, datos de las empresas, de los viajes y mercancías y, durante una operación, la posición del vehículo cuando el conductor activa el seguimiento.

3. Finalidad. Prestar el servicio, gestionar las operaciones y sus pagos y cumplir las obligaciones legales.

4. Conservación. Las posiciones del vehículo se borran tras el plazo de reclamaciones de la operación; el resto, mientras dure la relación y los plazos legales.

5. Derechos. Puedes ejercer tus derechos de acceso, rectificación, supresión, oposición, limitación y portabilidad en la dirección que indique la versión definitiva.$$,
 '2026-11-01T00:00:00Z');
