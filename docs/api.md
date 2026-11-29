# API REST

Referencia rápida de los endpoints implementados. Convenciones (rutas, errores, unidades) en
[backend.md](backend.md). Todas las rutas bajo `/api/**` exigen JWT salvo con el perfil `local`.

## Formatos comunes

- **Posición**: `{"lat": 37.3891, "lon": -5.9845}` (WGS84). En la BD es `geography(Point, 4326)`.
- **Fechas**: ISO 8601 con zona (`2026-12-10T06:00:00Z`); se devuelven en UTC.
- **Enums**: el valor de la BD en minúsculas (`draft`, `own_stop`…), también en filtros
  (`?status=published`).
- **Errores**: RFC 9457 (`application/problem+json`). `400` validación, `404` no existe o es de
  otra empresa, `409` duplicado o referencia inválida, `422` regla de negocio incumplida (el
  motivo va en `detail`).

## Empresas y vehículos

| Método | Ruta | Qué hace |
| --- | --- | --- |
| `GET` | `/api/organizations` | Lista empresas |
| `POST` | `/api/organizations` | Alta de empresa |
| `GET` | `/api/organizations/{orgId}` | Detalle |
| `GET` | `/api/organizations/{orgId}/vehicles` | Vehículos de la empresa |
| `POST` | `/api/organizations/{orgId}/vehicles` | Alta de vehículo (valores por defecto de lona 13,60 m) |

## Viajes (E3-2, E6-2)

| Método | Ruta | Qué hace |
| --- | --- | --- |
| `GET` | `/api/organizations/{orgId}/trips[?status=]` | Resumen de los viajes de la empresa |
| `POST` | `/api/organizations/{orgId}/trips` | Alta de viaje en `draft` con paradas y cargas propias |
| `GET` | `/api/organizations/{orgId}/trips/{tripId}` | Detalle con paradas, cargas y tramos |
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
  contacto).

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
- Aceptar **no crea todavía la reserva** ni el cobro: llegan con E9 (`confirmBooking`).
