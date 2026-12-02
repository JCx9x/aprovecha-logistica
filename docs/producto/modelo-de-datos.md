# Modelo de datos del MVP

> Fuente: documento "Modelo de datos y backlog del MVP" (noviembre de 2026). Esta es la copia versionada en el repositorio; si cambia, se actualiza aquí en un PR.

El modelo gira en torno a una idea: **la capacidad libre se calcula por tramo del viaje, a partir de las cargas asignadas a cada parada**, no se guarda como una cifra fija. Todo lo demás (matching, precio, contratación, pago y seguimiento) cuelga de tres entidades: el viaje con sus paradas, la mercancía y la reserva que las une.

El esquema completo está en [`schema_borrador.sql`](schema_borrador.sql) (27 tablas, PostgreSQL 16 + PostGIS). Es el borrador del que sale la primera migración de Flyway; **la fuente de verdad del esquema son las migraciones** del backend (ver [../base-de-datos.md](../base-de-datos.md)).

## Decisiones de diseño principales

1. **Empresa como sujeto contractual.** Los usuarios actúan siempre en nombre de una empresa (transportista o cargador). Facilita la verificación (CIF, autorización de transporte, seguro) y la facturación.
2. **Paradas ordenadas + cargas asignadas = capacidad por tramo.** Insertar una recogida y una entrega en un viaje es añadir dos paradas y una asignación de carga. La capacidad de cada tramo la recalcula el backend en la misma transacción.
3. **Prefiltro espacial en Postgres, ruta exacta en HERE.** PostGIS descarta de forma barata la mayoría de combinaciones; HERE solo calcula el desvío real de los mejores candidatos.
4. **Precio trazable.** Cada precio recomendado guarda sus entradas (km y minutos extra, peajes, espacio, peso) para poder explicarlo y calibrarlo con el piloto.
5. **GPS acotado por diseño.** Solo existe una sesión de seguimiento ligada a una reserva activa, con inicio, fin y retención definidos.
6. **Backoffice primero.** El piloto manual necesita que un operador pueda crear coincidencias y reservas a mano antes de que exista el motor automático.


## Entidades y relaciones

Son 27 tablas en seis módulos, que coinciden con los de la diapositiva de preparación técnica. Los nombres van en inglés en la base de datos y en español en la interfaz.

| Módulo | Tabla | Qué representa | Relaciones clave |
|---|---|---|---|
| Usuarios | `users` | Persona con cuenta, enlazada a Cognito por `cognito_sub`: email, nombre, teléfono, idioma | 1 usuario → N membresías |
| Usuarios | `organizations` | Empresa: CIF, razón social, tipo (`carrier`, `shipper`, `both`), estado de verificación, cuenta Stripe Connect | 1 empresa → N vehículos, viajes, mercancías |
| Usuarios | `memberships` | Usuario dentro de una empresa con rol: `owner`, `dispatcher`, `driver`, `shipper_user` | N:M usuarios ↔ empresas |
| Usuarios | `verification_documents` | Autorización de transporte, seguro de mercancías, CIF, DNI del conductor; caducidad y revisión | N por empresa o usuario |
| Operaciones | `vehicles` | Tráiler o conjunto: matrícula, tipo (`curtainsider` en el MVP), medidas interiores, carga útil kg, posiciones de palé, m³ | N por empresa |
| Operaciones | `saved_routes` | Rutas habituales para publicar en dos toques | N por empresa |
| Operaciones | `trips` | Viaje previsto o en curso: vehículo, conductor, estado, ruta (`LINESTRING`), desvío máximo, flexibilidad horaria | 1 viaje → N paradas, tramos y cargas |
| Operaciones | `trip_stops` | Parada ordenada: origen, recogida, entrega, destino o parada propia; punto, dirección, ventana horaria | N por viaje |
| Operaciones | `trip_legs` | Tramo entre dos paradas consecutivas con capacidad usada y libre (palés, kg, m³) y geometría; se recalcula | N por viaje, derivado |
| Operaciones | `trip_loads` | Carga asignada al viaje entre una parada de recogida y otra de entrega; propia del transportista o de una reserva | N por viaje; 0..1 por reserva |
| Operaciones | `shipments` | Mercancía publicada por un cargador: origen y destino (`POINT`), ventanas de recogida y entrega, totales, estado | 1 → N líneas |
| Operaciones | `shipment_items` | Línea de mercancía: tipo de palé, cantidad, medidas, peso, apilable, frágil | N por mercancía |
| Motor logístico | `matches` | Coincidencia viaje × mercancía: tramos afectados, desvío km y min, puntuación, estado, origen (`auto` o `manual`) | N:1 viaje, N:1 mercancía |
| Motor de precios | `price_estimates` | Precio recomendado y sus entradas: km y minutos extra, peajes, espacio, peso, versión de fórmula | 1 por coincidencia (o por recálculo) |
| Motor de precios | `offers` | Ronda de negociación: importe, quién la hace, caducidad, estado | N por coincidencia |
| Operaciones | `bookings` | Contrato aceptado: precio pactado, comisión, condiciones, estado de la operación | 1:1 oferta aceptada, 1:1 carga del viaje |
| Operaciones | `booking_events` | Historial de estados con fecha, autor y posición | N por reserva |
| Operaciones | `delivery_proofs` | Prueba de entrega o recogida: fotos, firma, nombre de quien recibe, observaciones, hora de registro en el móvil e identificador para no duplicarla al sincronizar sin cobertura | N por reserva |
| Operaciones | `incidents` | Incidencia: tipo, descripción, adjuntos, resolución; puede bloquear la liberación del pago | N por reserva |
| Integraciones | `payments` | Cobro al cargador y transferencia al transportista en Stripe: ids, importes, comisión, estado y cuándo toca transferir (`release_after`, la entrega más el retraso configurado) | 1..N por reserva |
| Integraciones | `tracking_sessions` | Ventana de seguimiento autorizada: inicio, fin, consentimiento del conductor | 1 por reserva activa (o por viaje con reservas) |
| Integraciones | `location_pings` | Posición GPS (`POINT`), velocidad, precisión, hora; tabla particionada con retención | N por sesión |
| Configuración | `legal_documents` y `legal_acceptances` | Versiones de las condiciones de uso y la política de privacidad (la vigente es la última publicada) y su aceptación expresa: persona, versión, fecha, IP y navegador | N versiones por tipo; 1 aceptación por persona y versión |
| Configuración | `platform_settings` | Ajustes que cambia el operador (comisión, cancelación, retraso del pago, parámetros del precio): clave, valor, quién y cuándo | 1 por ajuste cambiado |
| Comunicación | `conversations` y `messages` | Chat ligado a una coincidencia o reserva; mensajes con adjuntos y leído | 1 conversación por coincidencia; N mensajes |
| Transversal | `notifications`, `reviews`, `audit_log` | Avisos push y email, valoración mutua tras la entrega, registro de acciones sensibles | — |

**Estados principales**

- **Viaje:** `draft` → `published` → `in_progress` → `completed`, o `cancelled`.
- **Mercancía:** `draft` → `open` → `matched` → `booked` → `delivered`, o `expired` / `cancelled`. Si se cancela su reserva, `booked` → `open`.
- **Coincidencia:** `suggested` → `contacted` → `negotiating` → `accepted`, o `rejected` / `expired`.
- **Reserva:** `confirmed` → `paid` → `picked_up` → `in_transit` → `delivered` → `closed`, o `cancelled` antes de la recogida (desde `confirmed` o `paid`). Las incidencias van aparte (`incidents`) y retienen el pago sin parar la operación, así que el estado `incident` no se usa.
- **Pago:** `pending` → `held` → `released` (transferido al transportista) o `refunded` (reembolsado al cargador, del todo o salvo la penalización por cancelación tardía).


## Diagrama entidad-relación

```mermaid
erDiagram
  organizations ||--o{ memberships : tiene
  users ||--o{ memberships : pertenece
  organizations ||--o{ verification_documents : aporta
  organizations ||--o{ vehicles : posee
  organizations ||--o{ trips : publica
  organizations ||--o{ shipments : publica
  vehicles ||--o{ trips : realiza
  trips ||--o{ trip_stops : "paradas ordenadas"
  trips ||--o{ trip_legs : "tramos (derivados)"
  trips ||--o{ trip_loads : "cargas a bordo"
  trip_stops ||--o{ trip_loads : "recogida / entrega"
  shipments ||--o{ shipment_items : lineas
  trips ||--o{ matches : candidato
  shipments ||--o{ matches : candidata
  matches ||--o{ price_estimates : precio
  matches ||--o{ offers : negociacion
  matches ||--o| conversations : chat
  matches ||--o| bookings : "se convierte en"
  offers ||--o| bookings : aceptada
  bookings ||--|| trip_loads : ocupa
  bookings ||--o{ booking_events : historial
  bookings ||--o{ payments : pagos
  bookings ||--o{ delivery_proofs : pruebas
  bookings ||--o{ incidents : incidencias
  bookings ||--o{ tracking_sessions : seguimiento
  tracking_sessions ||--o{ location_pings : posiciones
```

Se lee de arriba abajo siguiendo una operación: empresa, viaje y mercancía; coincidencia, precio y oferta; reserva y lo que cuelga de ella (pago, GPS, pruebas e incidencias). La reserva se une a `trip_loads` en relación 1:1, y esa carga es la que ocupa capacidad en los tramos. Quedan fuera del dibujo `saved_routes`, `messages`, `reviews`, `notifications`, `audit_log` y las referencias a `users` (autor, conductor, revisor…).

## Capacidad por tramos

La capacidad libre de un tramo es la del vehículo menos todas las cargas que viajan en ese tramo, medida a la vez en posiciones de palé, kg y m³. Una carga "viaja" en los tramos que van desde su parada de recogida hasta la anterior a su parada de entrega.

```math
\text{libre}_i = \text{capacidad}_{vehículo} - \sum_{c \,:\, seq(recogida_c) \le i < seq(entrega_c)} \text{ocupación}_c
```

**Ejemplo de la presentación** (tráiler de 12 posiciones libres al salir):

| Tramo | Cargas a bordo | Posiciones libres |
|---|---|---|
| Albacete → Córdoba | ninguna | 12 |
| Córdoba → Sevilla | reserva A (4 palés) | 8 |
| Sevilla → Cádiz | ninguna | 12 |

**Cómo funciona en la base de datos**

1. El transportista publica el viaje con origen y destino. Si ya lleva carga propia, se registra como `trip_loads` con `source = 'own'` entre origen y destino (o entre las paradas que indique).
2. `trip_stops.seq` es un `numeric`, no un entero, para poder insertar una parada entre la 1 y la 2 con `seq = 1.5` sin renumerar.
3. Al confirmar una reserva se insertan dos paradas (recogida y entrega) y una fila en `trip_loads` que las referencia. En la misma transacción se bloquea el viaje (`SELECT … FOR UPDATE`) y se comprueba que ningún tramo afectado queda en negativo. Así se evita vender dos veces el mismo hueco.
4. El servicio de capacidad del backend regenera `trip_legs` del viaje (paradas consecutivas, geometría del tramo y capacidad libre). Es una tabla derivada que existe para que el matching consulte rápido; la fuente de verdad son paradas y cargas.

**Matching en dos pasos**

1. **Prefiltro en PostGIS** (milisegundos): viajes publicados o en curso cuya ruta pasa a menos de X km de la recogida y de la entrega (`ST_DWithin` sobre `geography`), con la recogida antes que la entrega en el sentido de la ruta (`ST_LineLocatePoint`), ventanas horarias compatibles y capacidad mínima suficiente en los tramos intermedios.
2. **Cálculo exacto con Amazon Location (datos HERE)** (solo los mejores candidatos): ruta de camión con las dos paradas insertadas para obtener km y minutos de desvío reales, peajes y restricciones. Se descartan los que superan el desvío máximo del transportista y se guarda el resultado en `matches`.

**Simplificaciones del MVP (a validar con el socio)**

- Se cuentan **posiciones de suelo** equivalentes a europalé (1.200 × 800 mm). Un palé americano o un bulto fuera de medida se convierte por superficie. Un tráiler de 13,60 m admite unas 33 posiciones de europalé a nivel de suelo.
- Se valida peso total frente a carga útil, pero **no** reparto por ejes ni orden de descarga (LIFO). La app avisa al conductor y él confirma que cabe.
- Apilable se guarda por línea pero el MVP no doble apila en el cálculo, para no prometer espacio que luego no existe.

## Convenciones del esquema

Distancias en metros, pesos en kg, volúmenes en m³, importes en céntimos (`int`), fechas en `timestamptz`. Geometrías en `geography(…, 4326)` para que `ST_DWithin` trabaje en metros sin proyectar. Ventanas horarias de la mercancía en `tstzrange` con índice GiST para cruzar solapes.

## Lo que falta por implementar sobre este modelo

- ~~Servicio Java `TripCapacityService` que regenera `trip_legs`~~: hecho al crear el viaje (E3-2, E6-2), con el ejemplo Albacete–Córdoba–Sevilla–Cádiz como test. También al confirmar una reserva (E9).
- ~~Caso de uso `confirmBooking(offerId)`~~: hecho (`BookingService.confirm`, al aceptar una oferta). El pago se crea cuando el cargador abre Stripe Checkout (E9-2, ver [pagos.md](../pagos.md)).
- Autorización en Spring Security: cada empresa ve sus filas; la contraparte ve viaje y mercancía solo a través de `matches` y `bookings`; las posiciones GPS solo las ve el cargador con una reserva activa en esa sesión.
- ~~Tarea programada que purga `location_pings` según `purge_after`~~: hecho (E11-6), con el plazo como ajuste del operador.
- **Pago retenido:** una autorización de tarjeta en Stripe caduca a los pocos días, así que no sirve para retener hasta la entrega. El modelo asume *separate charges and transfers*: se cobra al confirmar y se transfiere al transportista al cerrar la entrega. Quien custodia ese dinero entretanto es una pregunta para el abogado (ver [decisiones-abiertas.md](decisiones-abiertas.md)).

