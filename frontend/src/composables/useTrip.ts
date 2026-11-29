/**
 * Carga un viaje de la empresa activa con su vehículo: el indicado o, si no se indica, el viaje
 * «activo» (en ruta o el próximo publicado). Lo usan la web y la app del conductor.
 *
 * Se comparte con la app del conductor (mobile/): solo imports relativos.
 */
import { ref, watch, type Ref } from 'vue'
import { getTrip, listTrips, type Trip, type TripSummary } from '../api/trips'
import { listVehicles, type Vehicle } from '../api/vehicles'
import { useSessionStore } from '../stores/session'
import { pickActiveTrip } from '../utils/trip'

/** Posiciones de un tráiler de lona estándar si no se conoce el vehículo. */
export const DEFAULT_PALLET_POSITIONS = 33

export function useTrip(tripId?: Ref<string | undefined>) {
  const session = useSessionStore()
  const trips = ref<TripSummary[]>([])
  const trip = ref<Trip | null>(null)
  const vehicle = ref<Vehicle | null>(null)
  const loading = ref(true)
  const error = ref('')

  async function load() {
    loading.value = true
    error.value = ''
    try {
      await session.ensureLoaded()
      const orgId = session.orgId
      if (!orgId || !session.isCarrier) {
        trips.value = []
        trip.value = null
        vehicle.value = null
        return
      }
      trips.value = await listTrips(orgId)
      const id = tripId?.value ?? pickActiveTrip(trips.value)?.id
      trip.value = id ? await getTrip(orgId, id) : null
      vehicle.value = trip.value
        ? ((await listVehicles(orgId)).find((v) => v.id === trip.value!.vehicleId) ?? null)
        : null
    } catch (e) {
      error.value = e instanceof Error ? e.message : String(e)
    } finally {
      loading.value = false
    }
  }

  watch(() => [session.orgId, tripId?.value], load, { immediate: true })

  return { trips, trip, vehicle, loading, error, reload: load }
}
