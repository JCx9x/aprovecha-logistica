<script setup lang="ts">
import { computed, ref, toRef, watch } from 'vue'
import { RouterLink } from 'vue-router'
import AppIcon from '@/components/AppIcon.vue'
import TrailerGrid from '@/components/TrailerGrid.vue'
import { DEFAULT_PALLET_POSITIONS, useTrip } from '@/composables/useTrip'
import { listTripMatches, type Match } from '@/api/matches'
import { driverCandidates, listMembers, memberRoleLabel, type Member } from '@/api/organizations'
import {
  assignTripDriver,
  changeTripStatus,
  tripStatusLabel,
  type TripTransition,
} from '@/api/trips'
import { useSessionStore } from '@/stores/session'
import { formatEuros, formatKg, formatKm, formatM3 } from '@/utils/format'
import { toOpportunity } from '@/utils/opportunity'
import { formatDateTime, legStateLabel, legViews, trailerSlots } from '@/utils/trip'

const props = defineProps<{ id: string }>()
const session = useSessionStore()
const { trip, vehicle, loading, error, reload } = useTrip(toRef(props, 'id'))

const matches = ref<Match[]>([])
watch(trip, async (t) => {
  matches.value =
    t && session.orgId ? await listTripMatches(session.orgId, t.id).catch(() => []) : []
})

// Conductor del viaje: cualquier persona de la empresa, primero los conductores.
const members = ref<Member[]>([])
watch(
  () => session.orgId,
  async (orgId) => {
    members.value = orgId ? await listMembers(orgId).catch(() => []) : []
  },
  { immediate: true },
)
const candidates = computed(() => driverCandidates(members.value))
const driverName = computed(() => {
  const id = trip.value?.driverId
  if (!id) return null
  return members.value.find((m) => m.userId === id)?.fullName ?? 'Conductor asignado'
})
const canChangeDriver = computed(
  () => !!trip.value && trip.value.status !== 'completed' && trip.value.status !== 'cancelled',
)
const driverError = ref('')
const driverNotice = ref('')
const savingDriver = ref(false)
async function changeDriver(event: Event) {
  const value = (event.target as HTMLSelectElement).value
  driverError.value = ''
  driverNotice.value = ''
  if (!session.orgId || !trip.value) return
  savingDriver.value = true
  try {
    trip.value = await assignTripDriver(session.orgId, trip.value.id, value || null)
    driverNotice.value = value
      ? `${driverName.value} verá el viaje en su app y le hemos avisado.`
      : 'El viaje se ha quedado sin conductor.'
  } catch (e) {
    driverError.value = e instanceof Error ? e.message : String(e)
    ;(event.target as HTMLSelectElement).value = trip.value.driverId ?? ''
  } finally {
    savingDriver.value = false
  }
}

const total = computed(() => vehicle.value?.palletPositions ?? DEFAULT_PALLET_POSITIONS)
const legs = computed(() => (trip.value ? legViews(trip.value) : []))
const selectedLeg = ref<number | null>(null)
const leg = computed(
  () =>
    legs.value.find((l) => l.idx === selectedLeg.value) ??
    legs.value.find((l) => l.state === 'in_transit') ??
    legs.value[0],
)
const slots = computed(() =>
  trip.value && leg.value ? trailerSlots(trip.value, leg.value.idx, total.value) : [],
)
const freePct = computed(() =>
  (((leg.value?.freePositions ?? 0) / total.value) * 100).toLocaleString('es-ES', {
    maximumFractionDigits: 1,
  }),
)
const totalDistanceM = computed(
  () => trip.value?.routeLengthM ?? legs.value.reduce((sum, l) => sum + l.distanceM, 0),
)

const opportunities = computed(() =>
  matches.value
    .filter((m) => m.status !== 'rejected' && m.status !== 'expired')
    .map((m) =>
      toOpportunity(m, 'carrier', (i) => {
        const l = legs.value.find((x) => x.idx === i)
        return l ? `${l.from.address} → ${l.to.address}` : `Tramo ${i + 1}`
      }),
    ),
)
const legMatches = (idx: number) =>
  matches.value.filter((m) => m.fromLegIdx <= idx && idx <= m.toLegIdx).length

const stopName = (stopId: string) => trip.value?.stops.find((s) => s.id === stopId)?.address ?? '?'

// Transiciones de estado disponibles (la principal, en naranja, es captar carga).
const transitions = computed(() => {
  const status = trip.value?.status
  const list: { action: TripTransition; label: string }[] = []
  if (status === 'draft') list.push({ action: 'publish', label: 'Publicar' })
  if (status === 'published') list.push({ action: 'start', label: 'Iniciar viaje' })
  if (status === 'in_progress') list.push({ action: 'complete', label: 'Completar viaje' })
  if (status && status !== 'completed' && status !== 'cancelled')
    list.push({ action: 'cancel', label: 'Cancelar' })
  return list
})
const actionError = ref('')
async function transition(action: TripTransition) {
  actionError.value = ''
  if (!session.orgId || !trip.value) return
  try {
    await changeTripStatus(session.orgId, trip.value.id, action)
    await reload()
  } catch (e) {
    actionError.value = e instanceof Error ? e.message : String(e)
  }
}
</script>

<template>
  <nav class="crumbs small" aria-label="Ruta de navegación">
    <RouterLink to="/viajes" class="back-link"
      ><AppIcon name="arrow-left" :size="16" /> Volver a Mis viajes</RouterLink
    >
  </nav>

  <template v-if="!trip">
    <h1>Detalle del viaje</h1>
    <p v-if="loading" class="muted">Cargando…</p>
    <p v-else-if="error" class="error" role="alert">{{ error }}</p>
    <p v-else class="card muted">
      No encontramos este viaje en {{ session.org?.legalName ?? 'tu empresa' }}.
    </p>
  </template>

  <template v-else>
    <div class="page-head">
      <div>
        <h1>
          Detalle del viaje · {{ trip.stops[0]?.address }} →
          {{ trip.stops[trip.stops.length - 1]?.address }}
          <span class="badge badge-info badge-dot">{{ tripStatusLabel[trip.status] }}</span>
        </h1>
        <p class="muted">
          Tráiler de lona · Matrícula <strong>{{ vehicle?.plate ?? '-' }}</strong> · Salida:
          {{ formatDateTime(trip.departureAt) }} (±{{ trip.departureFlexMin }} min) · Desvío máx.:
          {{ trip.maxDetourKm }} km / {{ trip.maxDetourMin }} min
        </p>
        <p v-if="actionError" class="error small" role="alert">{{ actionError }}</p>
      </div>
      <div class="head-actions">
        <button
          v-for="t in transitions"
          :key="t.action"
          class="btn"
          :class="{ 'btn-link danger': t.action === 'cancel' }"
          type="button"
          @click="transition(t.action)"
        >
          {{ t.label }}
        </button>
        <RouterLink :to="`/mapa?viaje=${trip.id}`" class="btn btn-primary">
          <AppIcon name="plus" :size="16" /> Captar carga libre
        </RouterLink>
      </div>
    </div>

    <section class="card block">
      <div class="block-head">
        <h2 class="eyebrow-title"><AppIcon name="route" /> Tramos del itinerario</h2>
        <p class="muted small">Selecciona un tramo para ver la estiba del tráiler</p>
      </div>
      <div class="legs" role="tablist" aria-label="Tramos del viaje">
        <button
          v-for="l in legs"
          :key="l.idx"
          role="tab"
          type="button"
          class="leg"
          :aria-selected="leg?.idx === l.idx"
          @click="selectedLeg = l.idx"
        >
          <span class="leg-top">
            <span class="eyebrow">Tramo {{ l.idx + 1 }} · {{ legStateLabel[l.state] }}</span>
            <span class="badge badge-free">{{ l.freePositions }} palés libres</span>
          </span>
          <span class="strong leg-route">{{ l.from.address }} → {{ l.to.address }}</span>
          <span class="leg-bottom small">
            <span class="muted">{{ formatKm(l.distanceM) }} aprox.</span>
            <span class="strong">{{ legMatches(l.idx) }} coincidencias</span>
          </span>
        </button>
      </div>
    </section>

    <section v-if="leg" class="card block">
      <div class="block-head">
        <div>
          <h2>Planta de estiba · Semirremolque de lona</h2>
          <p class="muted small">
            Tramo {{ leg.from.address }} → {{ leg.to.address }} ({{ leg.freePositions }} palés
            libres / {{ total - leg.freePositions }} ocupados)
          </p>
        </div>
        <div v-if="vehicle" class="dims small">
          <span class="tag">L: {{ (vehicle.innerLengthMm / 1000).toLocaleString('es-ES') }} m</span
          ><span class="tag">A: {{ (vehicle.innerWidthMm / 1000).toLocaleString('es-ES') }} m</span
          ><span class="tag"
            >H: {{ (vehicle.innerHeightMm / 1000).toLocaleString('es-ES') }} m</span
          >
          <span class="badge badge-info">Carga disponible: {{ formatKg(leg.freeWeightKg) }}</span>
        </div>
      </div>
      <div class="legend panel small">
        <span
          ><i class="sw free" /> Capacidad libre:
          <strong>{{ leg.freePositions }} palés ({{ freePct }} %)</strong></span
        >
        <span
          ><i class="sw occ" /> Capacidad ocupada:
          <strong>{{ total - leg.freePositions }} palés</strong></span
        >
      </div>
      <TrailerGrid :slots="slots" />
    </section>

    <section class="card block flush">
      <div class="block-head padded">
        <div>
          <h2>Balance técnico por tramo</h2>
          <p class="muted small">Espacio libre y coincidencias por tramo</p>
        </div>
        <span class="badge badge-info">{{ opportunities.length }} coincidencias</span>
      </div>
      <div class="table-wrap">
        <table class="table">
          <thead>
            <tr>
              <th>Tramo</th>
              <th>Distancia</th>
              <th>Palés libres</th>
              <th class="num">Peso libre</th>
              <th class="num">Volumen libre</th>
              <th class="num">M. lineales</th>
              <th class="num">Coincidencias</th>
              <th>Estado</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="l in legs" :key="l.idx">
              <td class="strong">{{ l.from.address }} → {{ l.to.address }}</td>
              <td>{{ formatKm(l.distanceM) }} aprox.</td>
              <td>
                <span class="badge badge-free">{{ l.freePositions }} palés libres</span>
              </td>
              <td class="num">{{ formatKg(l.freeWeightKg) }}</td>
              <td class="num">{{ formatM3(l.freeVolumeM3) }}</td>
              <td class="num">{{ l.freeLinearM.toLocaleString('es-ES') }} m</td>
              <td class="num strong">{{ legMatches(l.idx) }}</td>
              <td>
                <span class="badge" :class="{ 'badge-info': l.state === 'in_transit' }">{{
                  legStateLabel[l.state]
                }}</span>
              </td>
            </tr>
          </tbody>
          <tfoot>
            <tr>
              <td class="strong">Totales ruta ({{ formatKm(totalDistanceM) }})</td>
              <td colspan="5"></td>
              <td class="num strong">{{ opportunities.length }}</td>
              <td>{{ legs.length }} tramos</td>
            </tr>
          </tfoot>
        </table>
      </div>
    </section>

    <div class="layout">
      <section class="stack">
        <h2 class="eyebrow-title">
          <AppIcon name="layers" /> Manifiesto de cargas ({{ trip.loads.length }})
        </h2>
        <article v-for="load in trip.loads" :key="load.id" class="card manifest">
          <div class="manifest-head">
            <div>
              <p class="small">
                <span class="tag dark">{{
                  load.source === 'own' ? 'Carga propia' : 'Reserva JunCan'
                }}</span>
              </p>
              <h3>{{ stopName(load.pickupStopId) }} → {{ stopName(load.dropoffStopId) }}</h3>
            </div>
            <div class="right">
              <p class="strong">{{ load.palletPositions }} palés</p>
              <p class="muted small">
                {{ formatKg(load.weightKg) }} · {{ formatM3(Number(load.volumeM3)) }}
              </p>
            </div>
          </div>
        </article>
        <p v-if="trip.loads.length === 0" class="card muted">
          El tráiler sale vacío: toda la capacidad está libre.
        </p>
      </section>

      <aside class="stack">
        <h2 class="eyebrow-title"><AppIcon name="euro" /> Monetizar huecos libres</h2>
        <section class="monetize">
          <span class="badge badge-warning">Oportunidad inmediata</span>
          <h3 v-if="leg">{{ leg.freePositions }} palés libres en el tramo seleccionado</h3>
          <p class="small light">
            {{
              opportunities.length
                ? `Hay ${opportunities.length} mercancías compatibles con tu ruta.`
                : 'Todavía no hay mercancías compatibles con tu ruta.'
            }}
          </p>
          <RouterLink
            v-for="o in opportunities.slice(0, 2)"
            :key="o.matchId"
            :to="o.link"
            class="mini-offer"
          >
            <span class="mini-top">
              <span class="small strong link-color">{{ o.origin }} → {{ o.destination }}</span>
              <strong>{{
                o.priceCents != null ? `+${formatEuros(o.priceCents)}` : 'A negociar'
              }}</strong>
            </span>
            <span class="small">{{ o.pallets }} palés · {{ formatKg(o.weightKg) }}</span>
            <span class="small muted">Desvío estimado: {{ formatKm(o.detourM) }}</span>
          </RouterLink>
          <RouterLink :to="`/mapa?viaje=${trip.id}`" class="btn btn-secondary btn-block">
            <AppIcon name="search" :size="16" /> Ver cargas en el mapa
          </RouterLink>
        </section>
        <section class="card">
          <p class="eyebrow">Vehículo y conductor</p>
          <p class="strong">{{ vehicle?.plate ?? 'Vehículo sin datos' }}</p>
          <label v-if="canChangeDriver" class="field small"
            >Conductor
            <select
              :value="trip.driverId ?? ''"
              :disabled="savingDriver"
              data-test="driver"
              @change="changeDriver"
            >
              <option value="">Sin conductor asignado</option>
              <option v-for="m in candidates" :key="m.userId" :value="m.userId">
                {{ m.fullName }} · {{ memberRoleLabel[m.role] }}
              </option>
            </select>
          </label>
          <p v-else class="muted small">
            {{ driverName ? `Conductor: ${driverName}` : 'Sin conductor asignado' }}
          </p>
          <p v-if="driverNotice" class="muted small" role="status">{{ driverNotice }}</p>
          <p v-if="driverError" class="error small" role="alert">{{ driverError }}</p>
          <p
            v-if="canChangeDriver && !candidates.some((m) => m.role === 'driver')"
            class="muted small"
          >
            Para asignar a otra persona, invita a tus conductores desde
            <RouterLink to="/empresas">Empresas y vehículos</RouterLink>.
          </p>
          <dl v-if="vehicle" class="telemetry small">
            <dt>Carga útil</dt>
            <dd>{{ formatKg(vehicle.payloadKg) }}</dd>
            <dt>Volumen</dt>
            <dd>{{ formatM3(Number(vehicle.volumeM3)) }}</dd>
          </dl>
        </section>
      </aside>
    </div>
  </template>
</template>

<style scoped>
.crumbs {
  display: flex;
  align-items: baseline;
  gap: 8px;
}
h1 {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 12px;
}
.head-actions {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}
.block {
  display: grid;
  gap: 16px;
  margin-bottom: 16px;
}
.block.flush {
  padding: 0;
  overflow: hidden;
}
.padded {
  padding: 24px 24px 0;
}
.block-head {
  display: flex;
  flex-wrap: wrap;
  justify-content: space-between;
  align-items: center;
  gap: 12px;
}
.eyebrow-title {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 16px;
}
.legs {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(220px, 1fr));
  gap: 12px;
}
.leg {
  display: grid;
  gap: 8px;
  padding: 14px;
  border: 1px solid var(--color-border);
  border-radius: var(--radius);
  background: var(--color-surface);
  font: inherit;
  text-align: left;
  color: var(--color-primary);
  cursor: pointer;
}
.leg[aria-selected='true'] {
  border: 2px solid var(--color-primary-light);
  background: var(--color-primary-soft);
}
.leg-top,
.leg-bottom {
  display: flex;
  justify-content: space-between;
  gap: 8px;
}
.leg-route {
  font-size: 16px;
}
.dims {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
}
.legend {
  display: flex;
  flex-wrap: wrap;
  gap: 8px 32px;
}
.legend span {
  display: inline-flex;
  align-items: center;
  gap: 8px;
}
.sw {
  display: inline-block;
  width: 14px;
  height: 14px;
  border-radius: 3px;
}
.sw.free {
  background: var(--color-free);
}
.sw.occ {
  background: var(--color-occupied);
}
.table-wrap {
  overflow-x: auto;
}
.table tfoot td {
  background: var(--color-surface-alt);
  border-bottom: 0;
}
.layout {
  display: grid;
  grid-template-columns: minmax(0, 1fr) 340px;
  gap: 16px;
  align-items: start;
}
.manifest {
  display: grid;
  gap: 12px;
}
.manifest-head,
.manifest-foot {
  display: flex;
  flex-wrap: wrap;
  justify-content: space-between;
  align-items: center;
  gap: 8px;
}
.danger {
  color: var(--color-error);
}
.right {
  text-align: right;
}
.load-status {
  margin-left: 8px;
}
.tag.dark {
  background: var(--color-primary);
  color: #fff;
  font-weight: 600;
}
.manifest-body {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(220px, 1fr));
  gap: 16px;
}
.manifest-body p + p {
  margin-top: 4px;
}
.monetize {
  display: grid;
  gap: 12px;
  padding: 20px;
  border-radius: var(--radius);
  background: var(--color-primary);
  color: #fff;
}
.monetize h3 {
  color: #fff;
}
.monetize .badge {
  justify-self: start;
}
.light {
  color: #a9c6d8;
}
.mini-offer {
  display: grid;
  gap: 2px;
  padding: 12px;
  border-radius: var(--radius);
  background: var(--color-surface);
  color: var(--color-text);
  text-decoration: none;
}
.mini-top {
  display: flex;
  justify-content: space-between;
  gap: 8px;
}
.link-color {
  color: var(--color-primary-light);
}
.telemetry {
  display: grid;
  grid-template-columns: 1fr auto;
  gap: 6px;
  margin: 12px 0 0;
  padding: 12px;
  border-radius: var(--radius);
  background: var(--color-surface-alt);
}
.telemetry dd {
  margin: 0;
  font-weight: 600;
}

@media (max-width: 960px) {
  .layout {
    grid-template-columns: 1fr;
  }
}
</style>
