/** Formateo de magnitudes para la interfaz (español de España). */

const euros = new Intl.NumberFormat('es-ES', {
  style: 'currency',
  currency: 'EUR',
  maximumFractionDigits: 0,
  useGrouping: true,
})
const eurosWithCents = new Intl.NumberFormat('es-ES', {
  style: 'currency',
  currency: 'EUR',
  useGrouping: true,
})

/** Importe en céntimos → "280 €" (o "82,50 €" si tiene céntimos o se pide). */
export function formatEuros(cents: number, withCents = cents % 100 !== 0): string {
  return (withCents ? eurosWithCents : euros).format(cents / 100)
}

/** Kilogramos → "2.400 kg". */
export function formatKg(kg: number): string {
  return `${kg.toLocaleString('es-ES', { useGrouping: true })} kg`
}

/** Metros → "355 km" (redondeado a km). */
export function formatKm(meters: number): string {
  return `${Math.round(meters / 1000).toLocaleString('es-ES', { useGrouping: true })} km`
}

/** Minutos → "3 h 45 min", "45 min". */
export function formatDuration(minutes: number): string {
  const h = Math.floor(minutes / 60)
  const m = minutes % 60
  if (h === 0) return `${m} min`
  return m === 0 ? `${h} h` : `${h} h ${m} min`
}

/** Volumen en m³ con dos decimales como máximo → "6,14 m³". */
export function formatM3(m3: number): string {
  return `${m3.toLocaleString('es-ES', { maximumFractionDigits: 2 })} m³`
}
