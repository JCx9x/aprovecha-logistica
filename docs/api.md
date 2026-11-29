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
