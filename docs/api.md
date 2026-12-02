# API REST

Referencia rápida de los endpoints implementados. Convenciones (rutas, errores, unidades) en
[backend.md](backend.md). Todas las rutas bajo `/api/**` exigen JWT salvo con el perfil `local`; las de
`/api/organizations/{orgId}/…` exigen además ser miembro de esa empresa (ver
[autenticacion.md](autenticacion.md)).

## Formatos comunes

- **Posición**: `{"lat": 37.3891, "lon": -5.9845}` (WGS84). En la BD es `geography(Point, 4326)`.
- **Fechas**: ISO 8601 con zona (`2026-12-10T06:00:00Z`); se devuelven en UTC.
- **Enums**: el valor de la BD en minúsculas (`draft`, `own_stop`…), también en filtros
  (`?status=published`).
- **Errores**: RFC 9457 (`application/problem+json`). `400` validación, `401` sin token o token
  inválido, `403` no eres miembro de la empresa de la ruta, `404` no existe o es de otra empresa, `409` duplicado o referencia inválida, `422` regla de negocio incumplida (el
  motivo va en `detail`), `428` faltan por aceptar las condiciones legales vigentes
  (`"code": "legal_acceptance_required"`, ver [Condiciones legales](#condiciones-legales)).

## Usuario actual

| Método | Ruta | Qué hace |
| --- | --- | --- |
| `GET` | `/api/me` | Usuario del token (`id`, `email`, `fullName`, `phone`, `locale`, `operator`) y `memberships`: `orgId`, `legalName`, `kind`, `verification` y `role` (`owner`, `dispatcher`, `driver`, `shipper_user`) |
| `GET` | `/api/me/trips` | «Mi viaje»: viajes `published` o `in_progress` asignados al usuario como conductor, con el mismo formato que el detalle de viaje |
| `PUT` | `/api/me/phone` | `{"phone":"+34 600 000 000"}` (vacío lo borra): teléfono que verá la otra parte de una reserva en el chat. `400` si no es un teléfono |

El usuario se da de alta en `users` en su primera petición (ver
[arquitectura.md](arquitectura.md#seguridad)).

## Empresas y vehículos

| Método | Ruta | Qué hace |
| --- | --- | --- |
| `GET` | `/api/organizations` | Empresas del usuario (todas para el operador o en local) |
| `POST` | `/api/organizations` | Alta de empresa; quien la crea queda como `owner` |
| `GET` | `/api/organizations/{orgId}` | Detalle |
| `GET` | `/api/organizations/{orgId}/members` | Miembros: `userId`, `fullName`, `email`, `role` |
| `GET` | `/api/organizations/{orgId}/vehicles` | Vehículos de la empresa |
| `POST` | `/api/organizations/{orgId}/vehicles` | Alta de vehículo (valores por defecto de lona 13,60 m) |

## Verificación de empresas transportistas

| Método | Ruta | Qué hace |
| --- | --- | --- |
| `GET` | `/api/organizations/{orgId}/verification-documents` | Lista los documentos aportados y su estado |
| `POST` | `/api/organizations/{orgId}/verification-documents` | Sube un documento multipart (`file`, `docType`, `expiresOn` opcional) |
| `GET` | `/api/operator/verification-documents[?status=pending]` | El operador lista documentos para revisar |
| `POST` | `/api/operator/verification-documents/{documentId}/approve` | Aprueba un documento pendiente |
| `POST` | `/api/operator/verification-documents/{documentId}/reject` | Rechaza un documento con `{"reason":"…"}` |

`docType` admite `tax_id` (CIF/NIF), `transport_licence` (tarjeta de transporte) y
`goods_insurance` (seguro de mercancías). Una empresa transportista pasa a `verified` cuando sus
tres documentos más recientes están aprobados. Los endpoints anidados respetan la pertenencia a
la empresa; los endpoints bajo `/api/operator` requieren el grupo de Cognito `operators`.

## Viajes (E3-2, E6-2)

| Método | Ruta | Qué hace |
| --- | --- | --- |
| `GET` | `/api/organizations/{orgId}/trips[?status=]` | Resumen de los viajes de la empresa |
| `POST` | `/api/organizations/{orgId}/trips` | Alta de viaje en `draft` con paradas y cargas propias |
| `GET` | `/api/organizations/{orgId}/trips/{tripId}` | Detalle con paradas, cargas y tramos |
| `PUT` | `/api/organizations/{orgId}/trips/{tripId}/driver` | Asigna conductor `{"driverId": "…"}` o lo quita con `null`; tiene que ser miembro de la empresa y no `shipper_user`, y el viaje no puede estar completado ni cancelado (`422`). El conductor nuevo recibe el aviso `trip_assigned` |
| `POST` | `/api/organizations/{orgId}/trips/{tripId}/stops/{stopId}/arrive` | Marca `arrivedAt` de la parada (viaje `in_progress`) |
| `POST` | `/api/organizations/{orgId}/trips/{tripId}/stops/{stopId}/depart` | Marca `departedAt` (exige la llegada) |
| `POST` | `/api/organizations/{orgId}/trips/{tripId}/publish` | `draft → published` |
| `POST` | `/api/organizations/{orgId}/trips/{tripId}/start` | `published → in_progress` |
| `POST` | `/api/organizations/{orgId}/trips/{tripId}/complete` | `in_progress → completed` |
| `POST` | `/api/organizations/{orgId}/trips/{tripId}/cancel` | Cualquier estado no terminal `→ cancelled` |

Alta de viaje:

```json
{
  "vehicleId": "…",
  "departureAt": "2026-12-10T06:00:00Z",
  "departureFlexMin": 30, "maxDetourKm": 40, "maxDetourMin": 45, "priceFloorCents": 15000,
  "driverId": "…",
  "stops": [
    {"location": {"lat": 38.9943, "lon": -1.8585}, "address": "Albacete"},
    {"location": {"lat": 37.8882, "lon": -4.7794}, "address": "Córdoba"},
    {"location": {"lat": 36.5271, "lon": -6.2886}, "address": "Cádiz",
     "windowStart": "2026-12-10T16:00:00Z", "windowEnd": "2026-12-10T18:00:00Z"}
  ],
  "ownLoads": [
    {"pickupStopIndex": 1, "dropoffStopIndex": 2, "palletPositions": 4, "weightKg": 3000, "volumeM3": 8.5}
  ]
}
```

- Solo empresas `carrier` o `both`, con un vehículo propio y activo.
- La primera parada es `origin`, la última `destination` y las intermedias `own_stop`.
  `seq` se numera 1, 2, 3…
- `ownLoads` referencia paradas por su posición en `stops` (0 = origen). Opcional.
- La respuesta incluye `legs`: capacidad libre de cada tramo (`freePositions`, `freeWeightKg`,
  `freeVolumeM3`). Si una carga no cabe en algún tramo, `422`.
- `driverId` es opcional y tiene que ser miembro de la empresa (no `shipper_user`); si se
  indica, el conductor recibe el aviso `trip_assigned`. El resumen de `GET …/trips` también
  lleva `driverId`.
- Llegada y salida de paradas: con la hora del servidor, una sola vez cada una y en orden
  (llegada antes que salida); si no, `422`. Parada de otro viaje, `404`.
- `routeLengthM` sale de la ruta provisional (ver [base-de-datos.md](base-de-datos.md#rutas)).

## Mercancías (E4-1, E4-2)

| Método | Ruta | Qué hace |
| --- | --- | --- |
| `GET` | `/api/organizations/{orgId}/shipments[?status=]` | Resumen de las mercancías de la empresa |
| `POST` | `/api/organizations/{orgId}/shipments` | Alta en `draft` con líneas, ventanas y precio orientativo |
| `GET` | `/api/organizations/{orgId}/shipments/{shipmentId}` | Detalle con líneas y avisos |
| `POST` | `/api/organizations/{orgId}/shipments/{shipmentId}/publish` | `draft → open` |
| `POST` | `/api/organizations/{orgId}/shipments/{shipmentId}/cancel` | `draft`, `open` o `matched` `→ cancelled` |

Alta de mercancía:

```json
{
  "pickup":  {"location": {"lat": 37.8882, "lon": -4.7794}, "address": "Córdoba",
              "from": "2026-12-10T08:00:00Z", "to": "2026-12-10T12:00:00Z"},
  "dropoff": {"location": {"lat": 37.3891, "lon": -5.9845}, "address": "Sevilla",
              "from": "2026-12-10T14:00:00Z", "to": "2026-12-10T20:00:00Z"},
  "items": [
    {"quantity": 3, "heightMm": 1500, "weightKg": 1800},
    {"pallet": "american", "quantity": 1, "heightMm": 1200, "weightKg": 700, "stackable": true}
  ],
  "targetPriceCents": 18000,
  "notes": "Muelle 3"
}
```

- Solo empresas `shipper` o `both`. `createdBy` es el usuario del token (ver
  [arquitectura.md](arquitectura.md#seguridad)).
- Ventanas `[from, to)`: `to` posterior a `from`, y la entrega tiene que terminar después de que
  empiece la recogida; si no, `422`.
- Líneas: `pallet` por defecto `euro`. Largo y ancho por defecto 1.200 × 800 (europalé) o
  1.200 × 1.000 (americano); con `other` son obligatorios. `weightKg` es el peso total de la línea.
- Totales calculados por el backend: posiciones de suelo equivalentes a europalé
  (`ceil(cantidad × largo × ancho / 0,96 m²)` por línea, sin doble apilado), kg y m³.
- `warnings`: avisos en español si supera un tráiler de lona estándar (33 posiciones,
  24.000 kg o 89,96 m³). No impiden publicar.

## Coincidencias (E7-1, E7-2)

| Método | Ruta | Qué hace |
| --- | --- | --- |
| `POST` | `/api/organizations/{orgId}/shipments/{shipmentId}/matches/search[?radiusKm=30]` | Busca viajes compatibles, guarda las coincidencias nuevas y devuelve todas las de la mercancía |
| `GET` | `/api/organizations/{orgId}/matches[?status=]` | Coincidencias de todos los viajes y mercancías de la empresa, de la más reciente a la más antigua |
| `GET` | `/api/organizations/{orgId}/matches/{matchId}` | Detalle de una coincidencia (solo para las dos partes; si no, `404`) |
| `GET` | `/api/organizations/{orgId}/shipments/{shipmentId}/matches` | Coincidencias de una mercancía (lado cargador) |
| `GET` | `/api/organizations/{orgId}/trips/{tripId}/matches` | Coincidencias de un viaje (lado transportista) |

- La búsqueda exige mercancía `open` o `matched` (si no, `422`) y la pasa a `matched` cuando hay
  al menos una coincidencia. `radiusKm` entre 1 y 100.
- Un viaje es compatible si está `published` o `in_progress`, es de otra empresa, su ruta pasa a
  menos de `radiusKm` de la recogida y de la entrega en ese orden, sale a tiempo para la ventana
  de recogida, el desvío estimado no supera su `maxDetourKm` y los tramos afectados
  (`fromLegIdx..toLegIdx`) tienen posiciones, kg y m³ libres suficientes.
- Las coincidencias nuevas se crean `auto`/`suggested`; las existentes no se modifican.
- `detourM` es una **estimación** (ida y vuelta en línea recta desde la ruta) y `score` va de 100
  (sin desvío) a 0 (desvío máximo del transportista). Ordenadas por `score`.
- Cada coincidencia incluye `trip` y `shipment` con los datos operativos de la otra parte (sin
  contacto). `shipment` lleva también `pickupLocation` y `dropoffLocation` (`{"lat", "lon"}`).

## Precio recomendado (E8-1)

| Método | Ruta | Qué hace |
| --- | --- | --- |
| `GET` | `/api/organizations/{orgId}/matches/{matchId}/price-estimate` | Precio recomendado de la coincidencia con su explicación. Solo sus dos partes (si no, `404`) |

Se calcula la primera vez que se pide y se guarda en `price_estimates` con todas sus entradas
(`inputs`: parámetros de la fórmula, datos de la coincidencia y la explicación); se reutiliza
mientras no cambien la versión de la fórmula ni sus parámetros. Respuesta: `recommendedCents`,
`formulaVersion`, `extraKm`, `extraMin`, `carriedKm`, `spaceShare`, `weightShare`, `tollsCents`
(`null`: sin datos), `handlingCents`, `floorCents`, `floorApplied`, `estimated` (km en línea recta
por un factor de carretera) y `lines` (`concept`, `detail`, `cents`), la explicación que muestra la
web.

**Fórmula `coste-v1`** (parámetros por defecto entre paréntesis, configurables en
`juncan.pricing.*`):

```
km con la carga = distancia en línea recta recogida → entrega × factor de carretera (1,25)
km extra        = desvío de la coincidencia × factor de carretera
espacio         = máx(posiciones / posiciones del vehículo, kg / carga útil) × km con la carga × coste/km (1,79 €)
desvío          = km extra × coste/km
carga y descarga = recogida + entrega (15 € cada una)
precio          = (espacio + desvío + carga y descarga) × (1 + margen, 10 %), redondeado al euro
                  y nunca por debajo del suelo: el del viaje (priceFloorCents) o 50 €
```

Los peajes y los km reales llegarán con las rutas de camión (E6-1); el coste por km es el del
Observatorio de costes del transporte (T1 2026).

## Ofertas y negociación (E8-2)

Solo las dos empresas de la coincidencia (la del viaje y la de la mercancía) ven y hacen ofertas;
para cualquier otra, la coincidencia no existe (`404`).

| Método | Ruta | Qué hace |
| --- | --- | --- |
| `GET` | `/api/organizations/{orgId}/matches/{matchId}/offers` | Historial de ofertas, de la más antigua a la más reciente |
| `POST` | `/api/organizations/{orgId}/matches/{matchId}/offers` | Oferta o contraoferta |
| `POST` | `/api/organizations/{orgId}/matches/{matchId}/offers/{offerId}/accept` | La otra parte acepta: oferta `accepted` y coincidencia `accepted` |
| `POST` | `/api/organizations/{orgId}/matches/{matchId}/offers/{offerId}/reject` | La otra parte la rechaza |
| `POST` | `/api/organizations/{orgId}/matches/{matchId}/offers/{offerId}/withdraw` | Quien la hizo la retira |

Oferta: `{"amountCents": 15000, "conditions": "Descarga con transpaleta", "expiresInHours": 48}`
(`expiresInHours` opcional, de 1 a 168; 48 por defecto).

- Como mucho **una oferta pendiente por coincidencia**. Si la pendiente es de la otra parte, la
  nueva es una contraoferta y la anterior pasa a `countered`; si es tuya, `422` (retírala antes).
- Solo se aceptan o rechazan ofertas `pending` de la otra parte. Las caducadas pasan a `expired`
  al consultar o modificar la negociación.
- La primera oferta pasa la coincidencia de `suggested` a `negotiating`. Con la coincidencia
  cerrada (`accepted`, `rejected`, `expired`), el viaje fuera de `published`/`in_progress` o la
  mercancía fuera de `open`/`matched`, `422`.
- `madeByMe` indica si la oferta es de la empresa `orgId` de la ruta.
- Aceptar **crea la reserva** en la misma transacción (ver [Reservas](#reservas-e9)). Si la
  mercancía ya no cabe en los tramos del viaje, `422` y no se acepta nada: la oferta sigue
  `pending`.

## Reservas (E9)

Una reserva nace al aceptar una oferta y solo la ven sus dos empresas (transportista y cargador);
para cualquier otra, `404`. El cobro está en [Pagos](#pagos-con-stripe-connect-e9-1-e9-2); la
operación (recogida, entrega y GPS), en [la sección siguiente](#operación-recogida-entrega-y-seguimiento-gps-e11-1-e11-2-e11-3).

| Método | Ruta | Qué hace |
| --- | --- | --- |
| `GET` | `/api/organizations/{orgId}/bookings[?status=&matchId=]` | Reservas de la empresa como transportista o cargador, de la más reciente a la más antigua |
| `GET` | `/api/organizations/{orgId}/bookings/{bookingId}` | Detalle |
| `POST` | `/api/organizations/{orgId}/bookings/{bookingId}/cancel` | Cancela antes de la recogida (E9-4). Cuerpo opcional `{"reason"}` (hasta 500). Tras la recogida o ya cancelada, `422` |
| `POST` | `/api/organizations/{orgId}/bookings/{bookingId}/incidents` | Abre una incidencia (E11-4): `{"kind", "description"}` → `201`. Reserva cancelada o cerrada, `422` |
| `GET` | `/api/operator/incidents[?open=false]` | El operador lista las incidencias abiertas (o las últimas 200), con la reserva, las partes y la ruta |
| `POST` | `/api/operator/incidents/{incidentId}/resolve` | El operador resuelve: `{"outcome": "release"\|"refund", "resolution"}`. Ya resuelta, `422`; reembolso de un pago ya transferido, `422` |

Al aceptar la oferta, en una sola transacción:

1. La mercancía pasa a `booked` (1 mercancía = 1 reserva; una segunda reserva de la misma, `409`).
2. Se guarda la reserva en `confirmed` con el importe de la oferta (`priceCents`), la comisión
   (`platformFeeCents`, porcentaje de `BOOKING_FEE_PERCENT`, 5 por defecto, a cargo del
   transportista) y la versión de
   condiciones de uso vigente (`termsVersion`, que las dos partes han aceptado: ver
   [Condiciones legales](#condiciones-legales)), y su primer evento.
3. Se bloquea el viaje (`SELECT … FOR UPDATE`) y se insertan dos paradas, `pickup` y `dropoff`,
   con la dirección y las ventanas de la mercancía, en el tramo donde cae cada una sobre la ruta
   (como en el matching). Si las dos caen en el mismo tramo, van a un tercio y dos tercios de su
   `seq`. No se inserta en un tramo que el camión ya ha recorrido (`422`).
4. Se añade la carga (`trip_loads`, `source = booking`) con los totales de la mercancía y se
   regeneran los tramos; si alguno queda sin capacidad, `422` y se deshace todo.

Respuesta: `status`, `myRole` (`carrier` o `shipper`, el papel de `orgId`), `priceCents`,
`platformFeeCents`, `termsVersion`, `confirmedAt`, `carrier` y `shipper` (`orgId`, `legalName`),
`trip` (`id`, `status`, `departureAt`, `vehiclePlate`, `driverName`), `shipment` (totales y
`notes`), `pickup` y `dropoff` (la parada del viaje con `arrivedAt`/`departedAt`, que marca el
conductor), `events` (historial de estados) y `proofs` (pruebas de recogida y entrega, ver
abajo), `cancellation` e `incidents`. Pasa a `paid` cuando Stripe confirma el pago del cargador
(ver [Pagos](#pagos-con-stripe-connect-e9-1-e9-2)).

**Cancelación (E9-4).** Cualquiera de las dos partes cancela mientras la reserva está `confirmed`
o `paid`. Se guarda quién, cuándo, el motivo y la penalización (política en
[pagos.md](pagos.md#cancelación-e9-4)); se quitan del viaje la carga y sus dos paradas (vuelve la
capacidad), la mercancía vuelve a `open` y la coincidencia pasa a `rejected`. La mercancía se puede
reservar de nuevo en otro viaje. `cancellation` trae, sin cancelar, `canCancel`, `feeCents` (la
penalización si la empresa que consulta cancelara ahora) y `freeUntil` (hasta cuándo es gratis
para el cargador); cancelada, `cancelledAt`, `cancelledBy` (`carrier` o `shipper`), `reason` y
`feeCents` aplicada.

**Incidencias (E11-4).** `kind`: `delay`, `damage`, `missing`, `no_show` u `other`; `description`
obligatoria (hasta 2.000). Cada incidencia de `incidents` lleva `openedBy` (`carrier` o
`shipper`), `blocksPayout`, `createdAt` y, resuelta, `resolvedAt`, `outcome` y `resolution`. No
cambia el estado de la reserva (la operación sigue); abrirla y resolverla quedan en `events`.

## Pagos con Stripe Connect (E9-1, E9-2)

Solo en modo de pruebas y solo si hay `STRIPE_SECRET_KEY`; modelo, configuración y pruebas en
[pagos.md](pagos.md). Sin claves, `paymentsEnabled` es `false`, las acciones responden `422` y el
webhook `404`. Los errores de Stripe responden `502` con el motivo.

| Método | Ruta | Qué hace |
| --- | --- | --- |
| `GET` | `/api/organizations/{orgId}/payout-account` | Cuenta de cobros: `paymentsEnabled`, `status` (`disabled`, `not_connected`, `pending`, `active`), `detailsSubmitted`, `transfersActive`, `payoutsEnabled`. Si está a medias, consulta a Stripe |
| `POST` | `/api/organizations/{orgId}/payout-account/onboarding-link` | `{"url"}` del alta de Stripe; crea la cuenta Express la primera vez. Empresa cargadora, `422` |
| `POST` | `/api/organizations/{orgId}/payout-account/dashboard-link` | `{"url"}` del panel Express (exige el alta enviada) |
| `GET` | `/api/organizations/{orgId}/bookings/{bookingId}/payment` | Pago de la reserva (solo sus dos partes; si no, `404`) |
| `POST` | `/api/organizations/{orgId}/bookings/{bookingId}/payment/checkout` | `{"url"}` de Stripe Checkout. Solo el cargador (`422` para el transportista), con la reserva sin pagar y la cuenta del transportista activa |
| `POST` | `/api/operator/bookings/{bookingId}/payment/release` | El operador reintenta la transferencia de una reserva entregada (no transfiere con una incidencia abierta) |
| `POST` | `/api/operator/bookings/{bookingId}/payment/refund` | El operador reintenta el reembolso de una reserva cancelada o con reembolso decidido; si no, `422` |
| `POST` | `/api/public/stripe/webhook` | Webhook de Stripe (sin JWT; firma `Stripe-Signature`, `400` si no es válida) |

- **Aceptar una oferta** con los pagos activos exige que el transportista tenga la cuenta
  `active`; si no, `422`.
- **Pago** (`GET …/payment`): `paymentsEnabled`, `status` (`null` si aún no se ha empezado,
  `pending`, `held`, `released`, `refunded`, `failed`), `amountCents`, `feeCents`,
  `carrierAmountCents` (precio menos comisión), `canPay` (la empresa es el cargador y puede pagar),
  `heldAt`, `releasedAt`, `releaseAfter` (entregada la mercancía, desde cuándo se transferirá al
  transportista), `refundedCents`, `refundedAt`, `blockedByIncident` (transferencia retenida por
  una incidencia abierta) y `failureReason`.
- **Webhooks** que se procesan, una sola vez por id de evento: `checkout.session.completed` y
  `checkout.session.async_payment_succeeded` (pago `held`, reserva `paid`),
  `checkout.session.async_payment_failed` (`failed`), `checkout.session.expired`,
  `charge.refunded` (`refunded`) y `account.updated` (estado de la cuenta del transportista).
- **Transferencia**: al pasar la reserva a `delivered`, precio menos comisión a la cuenta del
  transportista; el pago queda `released`. Con una incidencia abierta no se transfiere hasta que
  el operador la resuelve con `release`.
- **Reembolso**: al cancelar o al resolver una incidencia con `refund`, ver
  [pagos.md](pagos.md#cancelación-e9-4).

## Operación: recogida, entrega y seguimiento GPS (E11-1, E11-2, E11-3)

Estados que recorre hoy la reserva: `confirmed → [paid] → picked_up → delivered`. La recogida
se admite desde `confirmed` o `paid` (no espera al pago); `in_transit`, `closed`, `incident` y
`cancelled` llegan con el resto de la operación.

| Método | Ruta | Qué hace |
| --- | --- | --- |
| `POST` | `/api/organizations/{orgId}/bookings/{bookingId}/pickup` | Recogida con su prueba (multipart) → `picked_up` |
| `POST` | `/api/organizations/{orgId}/bookings/{bookingId}/dropoff` | Entrega con su prueba (multipart) → `delivered` |
| `GET` | `/api/organizations/{orgId}/bookings/{bookingId}/proofs/{proofId}/photos/{n}` | Foto `n` (desde 0) de una prueba |
| `GET` | `/api/organizations/{orgId}/bookings/{bookingId}/proofs/{proofId}/signature` | Firma de una prueba (PNG) |
| `GET` | `/api/organizations/{orgId}/bookings/{bookingId}/tracking` | Estado del seguimiento y última posición |
| `POST` | `/api/organizations/{orgId}/bookings/{bookingId}/tracking` | El conductor lo activa con `{"consent": true}` |
| `POST` | `/api/organizations/{orgId}/bookings/{bookingId}/tracking/stop` | El conductor lo detiene |
| `GET` | `/api/organizations/{orgId}/tracking/sessions` | Sesiones activas del usuario en reservas de la empresa |
| `POST` | `/api/organizations/{orgId}/tracking/pings` | Lote de posiciones del conductor |

**Recogida y entrega.** Solo las registra el transportista (el cargador recibe `403`) con el
viaje `in_progress` (si no, `422`). Campos multipart: `photos` (0 a 6 imágenes JPEG, PNG, WebP o
HEIC, de hasta 10 MB), `signature` (imagen), `receiverName`, `remarks`, `lat` y `lon` (posición
del móvil, opcional), `clientRequestId` (UUID generado en el móvil, opcional), `recordedAt`
(ISO 8601, cuándo se registró en el móvil, opcional) y, solo en la recogida, `trackingConsent=true`.

- Recogida: exige al menos una foto. Pasa la reserva a `picked_up` y, con `trackingConsent`, abre
  el seguimiento.
- Entrega: exige `signature` y `receiverName` y que la recogida esté hecha. Pasa la reserva y la
  mercancía a `delivered` y cierra el seguimiento.
- En los dos casos se marca la llegada a la parada `pickup`/`dropoff` de la reserva si el
  conductor no lo había hecho, se guarda el evento en `events` y la prueba en `proofs`: `id`,
  `stage` (`pickup` o `dropoff`), `receiverName`, `remarks`, `photoCount`, `hasSignature`,
  `location`, `recordedAt` y `createdAt`. Responde la reserva actualizada. Repetir la recogida o
  la entrega, `422`.
- **Sin conexión** (la app guarda la prueba y la envía al recuperar la cobertura): si llega un
  `clientRequestId` que ya tiene una prueba de la misma etapa en esa reserva, no se registra nada
  y se responde `200` con la reserva tal cual (el reenvío es idempotente); con otra etapa, `422`.
  `recordedAt` es la hora de la prueba y de la llegada a la parada; sin ella, o si es futura
  (reloj del móvil adelantado), se toma la del servidor. `createdAt` es cuándo llegó.

Las dos partes descargan fotos y firma con las rutas de la tabla (`Cache-Control: no-store`).

**Seguimiento.** Una sesión (`tracking_sessions`) por reserva, ligada al conductor que dio su
consentimiento. Solo se activa con la mercancía a bordo (`picked_up` o `in_transit`; si no, `422`)
y con `consent: true` (`false`, `422`; sin el campo, `400`). La entrega o `…/tracking/stop` la
cierran. `GET …/tracking` responde a las dos partes con `state` (`none`, `active` o `ended`),
`startedAt`, `endedAt` y `lastPosition` (`location`, `recordedAt`, `speedKmh`, `accuracyM`), que
**solo llega mientras la sesión está activa**.

`POST …/tracking/pings` recibe `{"pings": [{"recordedAt", "location": {"lat", "lon"}, "speedKmh",
"accuracyM"}]}` (1 a 500; la app acumula las que no pudo enviar sin cobertura). Cada posición se
guarda en todas las sesiones activas del usuario en esa empresa (un camión con dos reservas a
bordo informa a los dos cargadores); se ignoran las anteriores al inicio de la sesión, las de
más de 5 minutos en el futuro y las repetidas. Responde `{"sessions", "accepted"}`; sin ninguna
sesión activa, `422`, y la app deja de enviar.

**Borrado de posiciones (E11-6).** Una tarea programada borra las posiciones de cada sesión
cerrada cuando pasan los días del ajuste `trackingRetentionDays` desde su fin (ver
[ajustes](#ajustes-de-la-plataforma)). La sesión sigue (`GET …/tracking` responde `ended`) y las
pruebas de recogida y entrega, con su ubicación, firma y fotos, no se borran.

## Backoffice del operador (E5-1, E5-2, E12-1)

Solo para el grupo `operators` (ver [autenticacion.md](autenticacion.md)); si no, `403`. Filtros
comunes: `corridor` (texto que aparece en alguna dirección; en las listas no distingue mayúsculas
ni tildes) y `from`/`to` (`AAAA-MM-DD`, incluidos).

| Método | Ruta | Qué hace |
| --- | --- | --- |
| `GET` | `/api/operator/trips[?corridor=&from=&to=]` | Viajes `published` o `in_progress` de todas las empresas, por salida. `from`/`to` sobre la fecha de salida; `corridor` sobre cualquier parada. Con `orgName`, paradas con posición, `freePositions` por tramo y `minFreePositions` |
| `GET` | `/api/operator/shipments[?corridor=&from=&to=]` | Mercancías `open` o `matched` de todas las empresas. `from`/`to` sobre el inicio de la recogida; `corridor` sobre recogida o entrega |
| `POST` | `/api/operator/matches` | Coincidencia manual `{"tripId", "shipmentId"}` → `201` con la coincidencia (`origin = manual`, `created_by` = operador). El viaje tiene que pasar el filtro del matching con 100 km de radio (si no, `422`); si ya existe, `422`; viaje o mercancía inexistente, `404` |
| `GET` | `/api/operator/metrics[?corridor=&from=&to=]` | Métricas del piloto. Sin fechas, los últimos 90 días |

La coincidencia manual pasa la mercancía a `matched` y las dos partes la ven y negocian como una
automática. Las dos partes reciben un aviso (`match_proposed`, ver [avisos.md](avisos.md)).

**Métricas** (fechas de alta; `corridor` en `ilike` sobre las direcciones de la mercancía, o de
cualquier parada para los viajes): `tripsPublished` y `shipmentsPublished` (no borradores),
`matches` y `manualMatches`, `bookings` (no canceladas), `cancelledBookings`, `deliveredBookings`,
`closeRate` (reservas / coincidencias, de 0 a 1; `null` sin coincidencias), `avgPriceCents` y
`avgPricePerPalletCents` (de las reservas no canceladas), `avgHoursToMatch` (horas desde el alta
de la mercancía hasta su reserva) y `openIncidents`. Se calculan con SQL de solo lectura
(`backoffice.PilotMetricsQueries`).

## Chat de una coincidencia (E10-1)

Solo las dos partes de la coincidencia; para otra empresa, `404`. Detalle en [avisos.md](avisos.md).

| Método | Ruta | Qué hace |
| --- | --- | --- |
| `GET` | `/api/organizations/{orgId}/matches/{matchId}/conversation` | `counterpart` (`orgId`, `legalName`), `bookingId` (nulo sin reserva), `contacts` (`fullName`, `role`, `phone`; vacío hasta reservar), `unread` y los últimos 200 `messages` |
| `GET` | `/api/organizations/{orgId}/matches/{matchId}/messages?after={id}` | Mensajes posteriores a `id`, del más antiguo al más reciente (máx. 200) |
| `POST` | `/api/organizations/{orgId}/matches/{matchId}/messages` | `{"body":"…"}` (1–2000 caracteres) → `201` con `id`, `matchId`, `senderOrgId`, `senderName`, `body`, `createdAt`, `readAt` |
| `POST` | `/api/organizations/{orgId}/matches/{matchId}/messages/read` | Marca como leídos los mensajes de la otra parte → `204` |

En tiempo real: STOMP sobre WebSocket en `/ws` con `Authorization: Bearer <jwt>` en el frame
`CONNECT`; suscripción a `/topic/matches/{matchId}`, que recibe cada mensaje con el mismo formato.

## Avisos (E10-2)

Del usuario del token. Detalle en [avisos.md](avisos.md).

| Método | Ruta | Qué hace |
| --- | --- | --- |
| `GET` | `/api/me/notifications[?unread=true]` | Últimos 50 avisos: `id`, `kind`, `orgId`, `title`, `body`, `link` (ruta de la web), `readAt`, `createdAt` |
| `GET` | `/api/me/notifications/unread-count` | `{"count": n}` |
| `POST` | `/api/me/notifications/{id}/read` | Marca uno como leído → `204`; `404` si no es suyo |
| `POST` | `/api/me/notifications/read-all` | Marca todos como leídos → `204` |
| `GET` | `/api/me/notification-settings` | `{"emailEnabled": true, "pushEnabled": true}` |
| `PUT` | `/api/me/notification-settings` | Cambia las dos preferencias (las dos obligatorias) |
| `POST` | `/api/me/push-devices` | `{"token":"<FCM>","platform":"android"\|"ios"\|"web"}` → `204`. Si el token era de otro usuario, pasa a este |
| `POST` | `/api/me/push-devices/unregister` | Mismo cuerpo: baja del dispositivo → `204`; `404` si no es suyo |

## Ajustes de la plataforma

El operador cambia en caliente, sin desplegar, los valores que antes solo venían de las
variables de entorno. Se guardan en `platform_settings`; sin fila, vale la propiedad de
`application.properties` (`defaultValue`). Se leen en cada uso, así que valen al momento en todas
las instancias. Sin ser operador, `403`.

| Método | Ruta | Qué hace |
| --- | --- | --- |
| `GET` | `/api/operator/settings` | `{"settings": [{key, value, defaultValue, min, max, decimal, updatedAt}]}`. `updatedAt` es `null` si el operador no lo ha cambiado |
| `PUT` | `/api/operator/settings` | `{"values": {"<key>": número \| null}}`: cambia los indicados (`null` vuelve al valor por defecto). Todos o ninguno: clave desconocida, fuera de rango o con decimales donde no caben, `422` |

| Clave | Qué es | Por defecto (propiedad) | Rango |
| --- | --- | --- | --- |
| `bookingFeePercent` | Comisión de la plataforma, % del precio (reservas nuevas) | 5 (`BOOKING_FEE_PERCENT`) | 0–50, 2 decimales |
| `cancellationFreeHours` | Horas antes de la recogida con cancelación gratuita | 24 (`BOOKING_FREE_CANCELLATION_HOURS`) | 0–720 |
| `cancellationLateFeePercent` | Penalización por cancelación tardía, % | 20 (`BOOKING_LATE_CANCELLATION_FEE_PERCENT`) | 0–100, 2 decimales |
| `payoutDelayHours` | Horas tras la entrega antes de transferir al transportista | 24 (`PAYOUT_DELAY_HOURS`) | 0–720 |
| `pricingCostPerKmCents` | Coste por km del precio recomendado, céntimos | 179 (`PRICING_COST_PER_KM_CENTS`) | 1–10000 |
| `pricingMarginPercent` | Margen del transportista en el precio recomendado, % | 10 (`PRICING_MARGIN_PERCENT`) | 0–100, 2 decimales |
| `pricingMinimumCents` | Precio recomendado mínimo, céntimos | 5000 (`PRICING_MINIMUM_CENTS`) | 0–1000000 |
| `trackingRetentionDays` | Días que se conservan las posiciones GPS tras cerrar el seguimiento; acortarlo vale también para las sesiones ya cerradas | 30 (`TRACKING_RETENTION_DAYS`) | 1–365 |

Un cambio en el precio cambia la huella de la fórmula: el siguiente `price-estimate` de cada
coincidencia se recalcula. El factor de carretera, la carga y descarga por parada y la velocidad
media siguen siendo solo propiedades.

## Condiciones legales

Cada persona acepta de forma expresa la versión vigente de las **condiciones generales de uso**
(`terms`) y de la **política de privacidad** (`privacy`). Se guarda quién, qué versión exacta,
cuándo, la IP y el navegador (`legal_acceptances`). Mientras falte alguna, el resto de la API
responde `428` (`config/LegalAcceptanceInterceptor`); quedan fuera `GET /api/me`, `/api/legal/**`
y el operador. La web y la app llevan entonces a la pantalla de aceptación.

Los textos los publica el operador sin desplegar: cada publicación es una versión nueva (no se
editan) y la vigente de cada tipo es la última publicada, así que publicar obliga a todos a
aceptarla otra vez. La migración `V12` crea textos **provisionales** (`borrador-2026-11`) hasta que
llegue la validación legal. La exigencia se desactiva con `LEGAL_REQUIRE_ACCEPTANCE=false`
(`juncan.legal.require-acceptance`; los tests lo hacen salvo `LegalApiIntegrationTest`).

| Método | Ruta | Qué hace |
| --- | --- | --- |
| `GET` | `/api/legal/status` | `{"pending", "documents": [{id, kind, version, title, body, publishedAt, acceptedAt}]}`: versión vigente de cada tipo (primero `terms`) y cuándo la aceptó la persona (`null` si no) |
| `POST` | `/api/legal/acceptances` | `{"documentIds": ["…"]}`: acepta esas versiones y devuelve el estado. `400` lista vacía; `422` si alguna no es la vigente (se acaba de publicar otra). Aceptar dos veces conserva la primera fecha |
| `GET` | `/api/operator/legal/documents` | Operador: todas las versiones, de la más reciente a la más antigua, con `current` y el número de `acceptances` |
| `POST` | `/api/operator/legal/documents` | Operador: `{"kind": "terms" \| "privacy", "version", "title", "body"}` publica una versión, vigente al momento → `201`. `400` validación; `422` versión repetida; sin ser operador, `403` |

`body` es texto plano: los párrafos se separan con una línea en blanco.

## Invitaciones de conductores (E2-3)

El propietario o gestor de una empresa transportista puede generar invitaciones de un solo uso.
El token se devuelve únicamente al crearla y no se almacena en claro.

| Método | Ruta | Qué hace |
| --- | --- | --- |
| `POST` | `/api/organizations/{orgId}/driver-invitations` | Crea una invitación; cuerpo `{email?, expiresInHours?}` (1–720 h; 168 por defecto) |
| `GET` | `/api/organizations/{orgId}/driver-invitations` | Lista invitaciones, con estado `PENDING`, `ACCEPTED`, `REVOKED` o `EXPIRED` |
| `POST` | `/api/organizations/{orgId}/driver-invitations/{id}/revoke` | Revoca una pendiente (`204`) |
| `POST` | `/api/invitations/{token}/accept` | Usuario autenticado acepta y se incorpora como `driver` |

La respuesta de creación incluye `inviteUrl` (`juncan://invite/<token>` por defecto). Si se indicó
email, el JWT del usuario que acepta debe contener el mismo email. Una invitación aceptada, revocada
o caducada no puede reutilizarse.
