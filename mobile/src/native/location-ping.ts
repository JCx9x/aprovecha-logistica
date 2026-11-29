/**
 * Posición GPS tal y como se guardará en `location_pings` (ver docs/producto/modelo-de-datos.md):
 * hora en UTC (ISO 8601), velocidad en km/h y precisión en metros, ambas con un decimal.
 */
export interface LocationPing {
  recordedAt: string
  latitude: number
  longitude: number
  speedKmh: number | null
  accuracyM: number | null
}

/** Lectura de GPS común al plugin nativo y al navegador. Velocidad en m/s, hora en ms epoch. */
export interface RawLocation {
  latitude: number
  longitude: number
  accuracy: number | null
  speed: number | null
  time: number | null
}

const roundOneDecimal = (value: number) => Math.round(value * 10) / 10

export function toLocationPing(raw: RawLocation, now: () => number = Date.now): LocationPing {
  return {
    recordedAt: new Date(raw.time ?? now()).toISOString(),
    latitude: raw.latitude,
    longitude: raw.longitude,
    speedKmh: raw.speed == null || raw.speed < 0 ? null : roundOneDecimal(raw.speed * 3.6),
    accuracyM: raw.accuracy == null ? null : roundOneDecimal(raw.accuracy),
  }
}
