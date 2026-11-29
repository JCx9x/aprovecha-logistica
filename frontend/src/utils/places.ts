/**
 * Localidades con coordenadas para los formularios mientras no haya geocodificador (decisión
 * abierta: proveedor de mapas). La API pide cada parada con su posición WGS84; el usuario elige
 * una localidad de esta lista o escribe «lat, lon». Coordenadas aproximadas del centro urbano.
 *
 * Se comparte con la app del conductor (mobile/): solo imports relativos.
 */
import type { GeoPoint } from '../api/trips'

export interface KnownPlace {
  name: string
  location: GeoPoint
}

const raw: [string, number, number][] = [
  ['A Coruña', 43.3623, -8.4115],
  ['Albacete', 38.9943, -1.8585],
  ['Alcalá de Henares', 40.4818, -3.3635],
  ['Algeciras', 36.1408, -5.4562],
  ['Alicante', 38.3452, -0.481],
  ['Almería', 36.834, -2.4637],
  ['Andújar', 38.0391, -4.0506],
  ['Antequera', 37.0194, -4.5612],
  ['Aranda de Duero', 41.6704, -3.6892],
  ['Ávila', 40.6565, -4.6818],
  ['Badajoz', 38.8794, -6.9707],
  ['Barcelona', 41.3874, 2.1686],
  ['Benavente', 42.0029, -5.6784],
  ['Bilbao', 43.263, -2.935],
  ['Burgos', 42.3439, -3.6969],
  ['Cáceres', 39.4753, -6.3724],
  ['Cádiz', 36.5271, -6.2886],
  ['Cartagena', 37.6257, -0.9966],
  ['Castellón de la Plana', 39.9864, -0.0513],
  ['Ciudad Real', 38.9848, -3.9274],
  ['Córdoba', 37.8882, -4.7794],
  ['Coslada (CTM Madrid)', 40.4238, -3.5613],
  ['Cuenca', 40.0704, -2.1374],
  ['Écija', 37.5423, -5.0826],
  ['Elche', 38.2669, -0.6984],
  ['Getafe', 40.3057, -3.7329],
  ['Gijón', 43.5322, -5.6611],
  ['Girona', 41.9794, 2.8214],
  ['Granada', 37.1773, -3.5986],
  ['Guadalajara', 40.629, -3.1662],
  ['Huelva', 37.2614, -6.9447],
  ['Huesca', 42.1401, -0.4089],
  ['Jaén', 37.7796, -3.7849],
  ['Jerez de la Frontera', 36.6866, -6.1361],
  ['León', 42.5987, -5.5671],
  ['Linares', 38.0951, -3.636],
  ['Lleida', 41.6176, 0.62],
  ['Logroño', 42.4627, -2.445],
  ['Lorca', 37.6713, -1.7017],
  ['Lugo', 43.0097, -7.5568],
  ['Madrid', 40.4168, -3.7038],
  ['Málaga', 36.7213, -4.4214],
  ['Manzanares', 38.999, -3.37],
  ['Mérida', 38.9161, -6.3437],
  ['Miranda de Ebro', 42.6865, -2.9469],
  ['Motilla del Palancar', 39.5617, -1.91],
  ['Murcia', 37.9922, -1.1307],
  ['Ourense', 42.3358, -7.8639],
  ['Oviedo', 43.3614, -5.8494],
  ['Palencia', 42.0095, -4.5288],
  ['Pamplona', 42.8125, -1.6458],
  ['Pontevedra', 42.431, -8.6444],
  ['Sagunto', 39.6797, -0.2784],
  ['Salamanca', 40.9701, -5.6635],
  ['San Sebastián', 43.3183, -1.9812],
  ['Santander', 43.4623, -3.81],
  ['Segovia', 40.9429, -4.1088],
  ['Sevilla', 37.3891, -5.9845],
  ['Soria', 41.7636, -2.4649],
  ['Talavera de la Reina', 39.9635, -4.8308],
  ['Tarragona', 41.1189, 1.2445],
  ['Teruel', 40.3456, -1.1065],
  ['Toledo', 39.8628, -4.0273],
  ['Valdepeñas', 38.7622, -3.3844],
  ['Valencia', 39.4699, -0.3763],
  ['Valladolid', 41.6523, -4.7245],
  ['Vigo', 42.2406, -8.7207],
  ['Vitoria-Gasteiz', 42.8467, -2.6716],
  ['Zamora', 41.5034, -5.7468],
  ['Zaragoza', 41.6488, -0.8891],
]

export const knownPlaces: KnownPlace[] = raw.map(([name, lat, lon]) => ({
  name,
  location: { lat, lon },
}))

const normalize = (text: string) => text.normalize('NFD').replace(/[̀-ͯ]/g, '').trim().toLowerCase()

const COORDS = /^(-?\d{1,2}(?:\.\d+)?)\s*,\s*(-?\d{1,3}(?:\.\d+)?)$/

/**
 * Posición de lo que ha escrito el usuario: una localidad de la lista (sin distinguir
 * mayúsculas ni tildes) o unas coordenadas «lat, lon». `null` si no se reconoce.
 */
export function findPlace(text: string): GeoPoint | null {
  const coords = COORDS.exec(text.trim())
  if (coords) {
    const lat = Number(coords[1])
    const lon = Number(coords[2])
    return Math.abs(lat) <= 90 && Math.abs(lon) <= 180 ? { lat, lon } : null
  }
  const key = normalize(text)
  return knownPlaces.find((p) => normalize(p.name) === key)?.location ?? null
}

const EARTH_RADIUS_M = 6_371_000

/** Distancia en línea recta (haversine) en metros. */
export function distanceM(a: GeoPoint, b: GeoPoint): number {
  const rad = (deg: number) => (deg * Math.PI) / 180
  const dLat = rad(b.lat - a.lat)
  const dLon = rad(b.lon - a.lon)
  const h =
    Math.sin(dLat / 2) ** 2 + Math.cos(rad(a.lat)) * Math.cos(rad(b.lat)) * Math.sin(dLon / 2) ** 2
  return Math.round(2 * EARTH_RADIUS_M * Math.asin(Math.sqrt(h)))
}
