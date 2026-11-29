<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import { RouterLink } from 'vue-router'
import AppIcon from '@/components/AppIcon.vue'
import CapacityBar from '@/components/CapacityBar.vue'
import OpportunityCard from '@/components/OpportunityCard.vue'
import TrailerGrid from '@/components/TrailerGrid.vue'
import { DEFAULT_PALLET_POSITIONS, useTrip } from '@/composables/useTrip'
import { listShipmentMatches, listTripMatches, type Match } from '@/api/matches'
import { listShipments } from '@/api/shipments'
import { tripStatusLabel } from '@/api/trips'
import { useSessionStore } from '@/stores/session'
import { formatKg } from '@/utils/format'
import { toOpportunity } from '@/utils/opportunity'
import { formatDateTime, legViews, nextStop, trailerSlots } from '@/utils/trip'

const apiStatus = ref<'cargando' | 'UP' | 'sin conexión'>('cargando')

onMounted(async () => {
  try {
    const res = await fetch('/actuator/health')
    apiStatus.value = res.ok ? 'UP' : 'sin conexión'
  } catch {
    apiStatus.value = 'sin conexión'
  }
})

const session = useSessionStore()
const { trips, trip, vehicle, loading, error } = useTrip()

// Oportunidades: como transportista, las coincidencias de mis viajes abiertos; como cargador
// (y si no tengo viajes), las de mis mercancías publicadas.
const matches = ref<Match[]>([])
const side = ref<'carrier' | 'shipper'>('carrier')
const matchesError = ref('')

async function loadMatches() {
  matchesError.value = ''
  matches.value = []
  const orgId = session.orgId
  if (!orgId) return
  try {
    const openTrips = trips.value.filter(
      (t) => t.status === 'published' || t.status === 'in_progress',
    )
    if (session.isCarrier && openTrips.length) {
      side.value = 'carrier'
      matches.value = (await Promise.all(openTrips.map((t) => listTripMatches(orgId, t.id)))).flat()
    } else if (session.isShipper) {
      side.value = 'shipper'
      const shipments = (await listShipments(orgId)).filter(
        (s) => s.status === 'open' || s.status === 'matched',
      )
      matches.value = (
        await Promise.all(shipments.map((s) => listShipmentMatches(orgId, s.id)))
      ).flat()
    }
  } catch (e) {
    matchesError.value = e instanceof Error ? e.message : String(e)
  }
}
watch(trips, loadMatches)

const opportunities = computed(() =>
  matches.value
    .filter((m) => m.status !== 'rejected' && m.status !== 'expired')
    .map((m) => toOpportunity(m, side.value)),
)

const sort = ref<'price' | 'detour'>('price')
const sortedOpportunities = computed(() =>
  [...opportunities.value].sort((a, b) =>
    sort.value === 'price' ? (b.priceCents ?? -1) - (a.priceCents ?? -1) : a.detourM - b.detourM,
  ),
)

const openTripCount = computed(
  () => trips.value.filter((t) => t.status === 'published' || t.status === 'in_progress').length,
)

const total = computed(() => vehicle.value?.palletPositions ?? DEFAULT_PALLET_POSITIONS)
const legs = computed(() => (trip.value ? legViews(trip.value) : []))
const currentLeg = computed(() => legs.value.find((l) => l.state === 'in_transit') ?? legs.value[0])
const slots = computed(() =>
  trip.value && currentLeg.value ? trailerSlots(trip.value, currentLeg.value.idx, total.value) : [],
)
const minFree = computed(() => Math.min(...legs.value.map((l) => l.freePositions)))
const minFreeKg = computed(() => Math.min(...legs.value.map((l) => l.freeWeightKg)))
const stops = computed(() => trip.value?.stops.map((s) => s.address) ?? [])
const next = computed(() => (trip.value ? nextStop(trip.value) : undefined))
</script>

<template>
  <section class="card hero">
    <div>
      <p class="eyebrow"><AppIcon name="truck" :size="14" /> Centro de control de tráfico</p>
      <h1>Panel de aprovechamiento logístico</h1>
      <p class="muted">Gestiona tu capacidad libre, optimiza rutas y reduce kilómetros en vacío.</p>
    </div>
    <dl class="kpis panel">
      <div>
        <dt class="muted small">Viajes abiertos</dt>
        <dd>{{ openTripCount }}</dd>
      </div>
      <div>
        <dt class="muted small">Coincidencias</dt>
        <dd>{{ opportunities.length }}</dd>
      </div>
    </dl>
  </section>

  <section class="actions">
    <article class="card action">
      <div class="action-head">
        <p class="eyebrow">
          Transportista / flota <span class="badge badge-free badge-dot">Capacidad libre</span>
        </p>
        <span class="action-icon"><AppIcon name="truck" :size="22" /></span>
      </div>
      <h2>Voy a realizar un viaje</h2>
      <p class="muted">
        Publica tus plazas libres por tramo (palés, kg y m³) y rentabiliza el retorno o trayecto.
      </p>
      <div class="action-foot">
        <span class="muted small"><AppIcon name="check-circle" :size="14" /> Sin coste fijo</span>
        <RouterLink to="/viajes/nuevo" class="btn btn-primary">
          Publicar viaje <AppIcon name="arrow-right" :size="16" />
        </RouterLink>
      </div>
    </article>
    <article class="card action">
      <div class="action-head">
        <p class="eyebrow">
          Cargador / fábrica <span class="badge badge-info">Encuentra hueco</span>
        </p>
        <span class="action-icon"><AppIcon name="package" :size="22" /></span>
      </div>
      <h2>Necesito transportar</h2>
      <p class="muted">
        Publica tu carga y encuentra camiones con hueco a tarifa justa de aprovechamiento directo.
      </p>
      <div class="action-foot">
        <span class="muted small"
          ><AppIcon name="check-circle" :size="14" /> Más barato que un flete completo</span
        >
        <RouterLink to="/envios/nuevo" class="btn btn-dark">
          Publicar mercancía <AppIcon name="plus" :size="16" />
        </RouterLink>
      </div>
    </article>
  </section>

  <div class="layout">
    <section class="stack" aria-labelledby="opps-title">
      <div class="list-head card">
        <div>
          <h2 id="opps-title">
            {{ side === 'carrier' ? 'Oportunidades en tu ruta' : 'Camiones para tus cargas' }}
            <span class="badge badge-free">{{ opportunities.length }} coincidencias</span>
          </h2>
          <p class="muted small">
            {{
              side === 'carrier'
                ? 'Mercancías paletizadas que encajan en los tramos y capacidad libre de tu flota.'
                : 'Viajes publicados con hueco suficiente en el trayecto de tus mercancías.'
            }}
          </p>
        </div>
        <div class="segmented" role="group" aria-label="Ordenar oportunidades">
          <button :aria-pressed="sort === 'price'" @click="sort = 'price'">Más rentables</button>
          <button :aria-pressed="sort === 'detour'" @click="sort = 'detour'">Menor desvío</button>
        </div>
      </div>
      <p v-if="matchesError" class="card error" role="alert">{{ matchesError }}</p>
      <OpportunityCard
        v-for="o in sortedOpportunities"
        :key="o.matchId"
        :opportunity="o"
        :side="side"
      />
      <p v-if="!matchesError && opportunities.length === 0" class="card muted">
        Todavía no hay coincidencias. Aparecen cuando un cargador publica mercancía compatible con
        un viaje publicado y lanza la búsqueda.
      </p>
    </section>

    <aside class="stack">
      <section v-if="trip" class="card trip">
        <div class="trip-head">
          <div>
            <p class="small">
              <span class="badge badge-info badge-dot">{{ tripStatusLabel[trip.status] }}</span>
              <span class="muted"> Salida {{ formatDateTime(trip.departureAt) }}</span>
            </p>
            <h2>Mi viaje activo</h2>
            <p class="small strong link-color">
              Tráiler de lona · {{ vehicle?.plate ?? 'vehículo sin datos' }}
            </p>
          </div>
          <span class="action-icon"><AppIcon name="truck" :size="20" /></span>
        </div>
        <div class="panel small">
          <span class="muted">Ruta planificada:</span>
          <p class="strong">{{ stops.join(' › ') }}</p>
        </div>
        <TrailerGrid :slots="slots" compact />
        <p class="eyebrow">Capacidad por tramos ({{ total }} palés)</p>
        <CapacityBar
          v-for="leg in legs"
          :key="leg.idx"
          :label="`${leg.idx + 1}. ${leg.from.address} → ${leg.to.address}`"
          :free="leg.freePositions"
          :total="total"
        />
        <div class="panel trip-totals">
          <div>
            <span class="muted small">Hueco mín. garantizado</span>
            <strong>{{ minFree }} palés</strong>
          </div>
          <div>
            <span class="muted small">Peso máx. disponible</span>
            <strong>{{ formatKg(minFreeKg) }}</strong>
          </div>
        </div>
        <div v-if="next" class="next-stop small">
          <AppIcon name="navigation" :size="18" />
          <div>
            <p class="eyebrow">Siguiente hito</p>
            <p class="strong">Próxima parada: {{ next.address }}</p>
            <p class="muted">
              {{
                next.windowStart
                  ? `Ventana desde ${formatDateTime(next.windowStart)}`
                  : 'Sin ventana horaria'
              }}
            </p>
          </div>
        </div>
        <div class="trip-actions">
          <RouterLink :to="`/viajes/${trip.id}`" class="btn">
            <AppIcon name="map-pin" :size="16" /> Ver detalle
          </RouterLink>
          <RouterLink :to="`/mapa?viaje=${trip.id}`" class="btn btn-secondary">
            <AppIcon name="map" :size="16" /> Ver en mapa
          </RouterLink>
        </div>
      </section>
      <section v-else class="card trip">
        <h2>Mi viaje activo</h2>
        <p v-if="loading" class="muted">Cargando…</p>
        <p v-else-if="error" class="error" role="alert">{{ error }}</p>
        <p v-else-if="!session.org" class="muted">
          Da de alta tu empresa en <RouterLink to="/empresas">Empresas y vehículos</RouterLink>
          para empezar.
        </p>
        <p v-else-if="!session.isCarrier" class="muted">
          {{ session.org.legalName }} es cargador: publica mercancía para ver camiones compatibles.
        </p>
        <p v-else class="muted">
          No tienes viajes abiertos. Publica uno para ofrecer tu capacidad libre.
        </p>
      </section>
    </aside>
  </div>

  <section class="shortcuts">
    <RouterLink to="/viajes" class="card shortcut">
      <AppIcon name="route" :size="22" />
      <div>
        <h3>Mis viajes</h3>
        <p class="muted small">Viajes publicados, en ruta y borradores.</p>
      </div>
    </RouterLink>
    <RouterLink to="/empresas" class="card shortcut">
      <AppIcon name="truck" :size="22" />
      <div>
        <h3>Vehículos guardados</h3>
        <p class="muted small">Tráileres registrados con ficha técnica y capacidad.</p>
      </div>
    </RouterLink>
    <div class="card shortcut">
      <AppIcon name="file" :size="22" />
      <div>
        <h3>Albaranes y facturación</h3>
        <p class="muted small">Portes completados y e-CMR firmados. Próximamente.</p>
      </div>
    </div>
  </section>

  <p class="muted small status">
    Estado de la API: <strong>{{ apiStatus }}</strong>
  </p>
</template>

<style scoped>
.hero {
  display: flex;
  flex-wrap: wrap;
  justify-content: space-between;
  align-items: center;
  gap: 16px;
  margin-bottom: 16px;
}
.hero h1 {
  margin: 6px 0 4px;
}
.eyebrow {
  display: flex;
  align-items: center;
  gap: 6px;
  flex-wrap: wrap;
}
.kpis {
  display: flex;
  gap: 24px;
  margin: 0;
}
.kpis dd {
  margin: 0;
  font-size: 20px;
  font-weight: 700;
  color: var(--color-primary);
}
.actions {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(300px, 1fr));
  gap: 16px;
  margin-bottom: 16px;
}
.action {
  display: grid;
  gap: 8px;
}
.action-head {
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
}
.action-icon {
  display: inline-grid;
  place-items: center;
  width: 40px;
  height: 40px;
  border-radius: var(--radius);
  background: var(--color-surface-alt);
  color: var(--color-primary);
}
.action-foot {
  display: flex;
  flex-wrap: wrap;
  justify-content: space-between;
  align-items: center;
  gap: 8px;
  margin-top: 16px;
}
.layout {
  display: grid;
  grid-template-columns: minmax(0, 1fr) 340px;
  gap: 16px;
  align-items: start;
}
.list-head {
  display: flex;
  flex-wrap: wrap;
  justify-content: space-between;
  align-items: center;
  gap: 12px;
  padding: 16px 20px;
}
.list-head h2 {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
  font-size: 18px;
}
.trip {
  display: grid;
  gap: 14px;
}
.trip-head {
  display: flex;
  justify-content: space-between;
}
.link-color {
  color: var(--color-primary-light);
}
.trip-totals {
  display: grid;
  grid-template-columns: 1fr 1fr;
  text-align: center;
}
.trip-totals > div {
  display: grid;
}
.trip-totals strong {
  font-size: 18px;
  color: var(--color-primary);
}
.next-stop {
  display: flex;
  gap: 12px;
  padding: 12px;
  border-radius: var(--radius);
  background: var(--color-primary-soft);
  color: var(--color-primary);
}
.trip-actions {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 8px;
}
.shortcuts {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(240px, 1fr));
  gap: 16px;
  margin-top: 24px;
}
.shortcut {
  display: flex;
  gap: 12px;
  color: var(--color-primary);
  text-decoration: none;
}
a.shortcut:hover {
  border-color: var(--color-primary-light);
}
.status {
  margin-top: 16px;
}

@media (max-width: 960px) {
  .layout {
    grid-template-columns: 1fr;
  }
}

/* Móvil: como en la maqueta móvil, primero el viaje activo y luego las oportunidades. */
@media (max-width: 768px) {
  .layout > aside {
    order: -1;
  }
  .hero {
    padding: 16px;
  }
  .hero h1 {
    font-size: 22px;
  }
}
</style>
