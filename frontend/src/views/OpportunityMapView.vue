<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { RouterLink, useRoute } from 'vue-router'
import AppIcon from '@/components/AppIcon.vue'
import OpportunityCard from '@/components/OpportunityCard.vue'
import { useTrip } from '@/composables/useTrip'
import { listTripMatches, type Match } from '@/api/matches'
import { tripStatusLabel } from '@/api/trips'
import { useSessionStore } from '@/stores/session'
import { formatEuros, formatKm } from '@/utils/format'
import { toOpportunity } from '@/utils/opportunity'
import { legViews } from '@/utils/trip'

const route = useRoute()
const session = useSessionStore()
const { trip, vehicle, loading, error } = useTrip(
  computed(() => (route.query.viaje as string | undefined) || undefined),
)

const matches = ref<Match[]>([])
watch(trip, async (t) => {
  matches.value =
    t && session.orgId ? await listTripMatches(session.orgId, t.id).catch(() => []) : []
})

const legs = computed(() => (trip.value ? legViews(trip.value) : []))
const legName = (i: number) => {
  const l = legs.value.find((x) => x.idx === i)
  return l ? `${l.from.address} → ${l.to.address}` : `Tramo ${i + 1}`
}
const opportunities = computed(() =>
  matches.value
    .filter((m) => m.status !== 'rejected' && m.status !== 'expired')
    .map((m) => ({ ...toOpportunity(m, 'carrier', legName), legIdx: m.fromLegIdx })),
)

const HOUR_MS = 60 * 60 * 1000
const windows = [
  { label: 'Hoy', hours: 24 },
  { label: 'Mañana', hours: 48 },
  { label: '7 días', hours: 24 * 7 },
  { label: 'Todas', hours: Infinity },
]
const palletRanges = [
  { label: '1-4', min: 1, max: 4 },
  { label: '5-8', min: 5, max: 8 },
  { label: '9-12', min: 9, max: 12 },
  { label: 'Todos', min: 1, max: 99 },
]

const windowSel = ref(windows.length - 1)
const rangeSel = ref(palletRanges.length - 1)
const maxDetourKm = ref(60)

const filtered = computed(() => {
  const r = palletRanges[rangeSel.value]!
  const limit = Date.now() + windows[windowSel.value]!.hours * HOUR_MS
  return opportunities.value.filter(
    (o) =>
      o.pallets >= r.min &&
      o.pallets <= r.max &&
      o.detourM <= maxDetourKm.value * 1000 &&
      new Date(o.pickupFrom).getTime() <= limit,
  )
})

// Mapa esquemático: las paradas proyectadas sobre el SVG y cada carga en el centro de su tramo
// (la API no expone aún la posición de recogida al transportista).
const W = 420
const H = 340
const PAD = 40
const points = computed(() => {
  const stops = trip.value?.stops ?? []
  if (stops.length === 0) return []
  const lats = stops.map((s) => s.location.lat)
  const lons = stops.map((s) => s.location.lon)
  const k = Math.cos((((Math.min(...lats) + Math.max(...lats)) / 2) * Math.PI) / 180)
  const minX = Math.min(...lons) * k
  const maxX = Math.max(...lons) * k
  const minY = Math.min(...lats)
  const maxY = Math.max(...lats)
  const scale = Math.min((W - 2 * PAD) / (maxX - minX || 1), (H - 2 * PAD) / (maxY - minY || 1))
  const offX = (W - (maxX - minX) * scale) / 2
  const offY = (H - (maxY - minY) * scale) / 2
  return stops.map((s) => ({
    name: s.address,
    x: Math.round(offX + (s.location.lon * k - minX) * scale),
    y: Math.round(H - offY - (s.location.lat - minY) * scale),
  }))
})
const routePath = computed(() =>
  points.value.map((p, i) => `${i === 0 ? 'M' : 'L'}${p.x} ${p.y}`).join(' '),
)
const markers = computed(() =>
  filtered.value.map((o, i) => {
    const a = points.value[o.legIdx]
    const b = points.value[o.legIdx + 1] ?? a
    const t = 0.35 + ((i * 0.15) % 0.4)
    return {
      id: o.matchId,
      x: a && b ? Math.round(a.x + (b.x - a.x) * t) : W / 2,
      y: a && b ? Math.round(a.y + (b.y - a.y) * t) : H / 2,
    }
  }),
)

const selectedId = ref<string | null>(null)
const selected = computed(
  () => filtered.value.find((o) => o.matchId === selectedId.value) ?? filtered.value[0],
)
const totalPotential = computed(() =>
  filtered.value.reduce((sum, o) => sum + (o.priceCents ?? 0), 0),
)
const currentLeg = computed(() => legs.value.find((l) => l.state === 'in_transit') ?? legs.value[0])
</script>

<template>
  <div class="map-head card">
    <span class="head-icon"><AppIcon name="navigation" :size="20" /></span>
    <div>
      <h1>Mapa de oportunidades de carga</h1>
      <p v-if="trip" class="muted small">
        {{ vehicle?.plate ?? 'Tráiler' }} · {{ tripStatusLabel[trip.status] }} ·
        {{ trip.stops.map((s) => s.address).join(' → ') }}
      </p>
      <p v-else-if="loading" class="muted small">Cargando…</p>
      <p v-else-if="error" class="error small" role="alert">{{ error }}</p>
      <p v-else class="muted small">
        No tienes viajes abiertos.
        <RouterLink to="/viajes/nuevo">Publica uno</RouterLink> para ver cargas en tu ruta.
      </p>
    </div>
    <span v-if="currentLeg" class="badge badge-free badge-dot"
      >{{ currentLeg.freePositions }} palés libres en el tramo actual</span
    >
  </div>

  <div class="layout">
    <aside class="stack">
      <section class="card filters">
        <h2>
          <AppIcon name="layers" /> Criterios de desvío y carga
          <span class="badge badge-info">{{ filtered.length }} coincidencias</span>
        </h2>
        <div class="field">
          Recogida
          <div class="segmented" role="group" aria-label="Ventana temporal">
            <button
              v-for="(w, i) in windows"
              :key="w.label"
              type="button"
              :aria-pressed="windowSel === i"
              @click="windowSel = i"
            >
              {{ w.label }}
            </button>
          </div>
        </div>
        <div class="field">
          Hueco (palés)
          <div class="segmented" role="group" aria-label="Número de palés">
            <button
              v-for="(r, i) in palletRanges"
              :key="r.label"
              type="button"
              :aria-pressed="rangeSel === i"
              @click="rangeSel = i"
            >
              {{ r.label }}
            </button>
          </div>
        </div>
        <label class="field">
          <span class="range-head"
            >Desvío máximo <strong>+{{ maxDetourKm }} km</strong></span
          >
          <input v-model.number="maxDetourKm" type="range" min="5" max="100" />
        </label>
      </section>
      <OpportunityCard v-for="o in filtered" :key="o.matchId" :opportunity="o" compact />
      <p v-if="filtered.length === 0" class="card muted">
        {{
          opportunities.length
            ? 'No hay cargas con esos criterios. Amplía el desvío o el hueco.'
            : 'Todavía no hay mercancías compatibles con este viaje.'
        }}
      </p>
    </aside>

    <section class="stack">
      <div class="map card">
        <p class="gps small">
          <span class="live" aria-hidden="true" /> Ruta provisional en línea recta entre paradas
        </p>
        <svg
          :viewBox="`0 0 ${W} ${H}`"
          role="img"
          aria-label="Ruta esquemática con las cargas compatibles"
        >
          <path
            :d="routePath"
            fill="none"
            stroke="var(--color-primary)"
            stroke-width="5"
            stroke-linecap="round"
            stroke-linejoin="round"
          />
          <circle
            v-for="p in points"
            :key="`stop-${p.name}-${p.x}`"
            :cx="p.x"
            :cy="p.y"
            r="6"
            fill="var(--color-primary)"
          />
          <g v-for="m in markers" :key="m.id">
            <circle
              :cx="m.x"
              :cy="m.y"
              r="9"
              :fill="
                selected?.matchId === m.id ? 'var(--color-accent)' : 'var(--color-primary-light)'
              "
              stroke="#fff"
              stroke-width="3"
              class="marker"
              tabindex="0"
              role="button"
              aria-label="Ver carga"
              @click="selectedId = m.id"
              @keydown.enter="selectedId = m.id"
            />
          </g>
          <text
            v-for="p in points"
            :key="`label-${p.name}-${p.x}`"
            :x="p.x + 12"
            :y="p.y + 4"
            class="map-label"
          >
            {{ p.name }}
          </text>
        </svg>
        <div v-if="selected" class="popup">
          <span class="badge badge-warning">Carga sugerida</span>
          <p class="popup-top">
            <strong>{{ selected.origin }} → {{ selected.destination }}</strong>
            <strong>{{
              selected.priceCents != null ? formatEuros(selected.priceCents) : 'A negociar'
            }}</strong>
          </p>
          <p class="small muted">
            +{{ formatKm(selected.detourM) }} desvío · {{ selected.pallets }} palés ·
            {{ selected.window }}
          </p>
          <RouterLink :to="selected.link" class="btn btn-primary btn-block">
            Ver y negociar la carga
          </RouterLink>
        </div>
        <div class="map-legend small">
          <span><i class="ln" /> Ruta asignada</span>
          <span><i class="pt" /> Oportunidad</span>
          <span><i class="pt sel" /> Seleccionada</span>
        </div>
        <div class="potential">
          <span class="eyebrow light">Potencial en ruta</span>
          <strong>+{{ formatEuros(totalPotential) }}</strong>
        </div>
      </div>
      <div v-if="trip" class="card express">
        <AppIcon name="shield" :size="22" />
        <div>
          <h3>Aceptación exprés sin desvío documental</h3>
          <p class="muted small">
            e-CMR generado automáticamente al confirmar cualquier carga en el mapa.
          </p>
        </div>
        <RouterLink :to="`/viajes/${trip.id}`" class="btn btn-secondary">Ver el viaje</RouterLink>
      </div>
    </section>
  </div>
</template>

<style scoped>
.map-head {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 12px;
  margin-bottom: 16px;
  padding: 16px 20px;
}
.map-head h1 {
  font-size: 20px;
}
.map-head .badge {
  margin-left: auto;
}
.head-icon {
  display: inline-grid;
  place-items: center;
  width: 40px;
  height: 40px;
  border-radius: var(--radius);
  background: var(--color-primary);
  color: #fff;
}
.layout {
  display: grid;
  grid-template-columns: 380px minmax(0, 1fr);
  gap: 16px;
  align-items: start;
}
.filters {
  display: grid;
  gap: 14px;
}
.filters h2 {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
  font-size: 16px;
}
.range-head {
  display: flex;
  justify-content: space-between;
}
.map {
  position: relative;
  min-height: 520px;
  background: var(--color-surface-alt);
  overflow: hidden;
}
.map svg {
  width: 100%;
  max-height: 560px;
}
.map-label {
  font-size: 12px;
  font-weight: 600;
  fill: var(--color-primary);
}
.marker {
  cursor: pointer;
}
.gps {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  padding: 6px 12px;
  border-radius: 999px;
  background: var(--color-surface);
  border: 1px solid var(--color-border);
  font-weight: 600;
}
.live {
  width: 8px;
  height: 8px;
  border-radius: 50%;
  background: var(--color-primary-light);
}
.popup {
  position: absolute;
  top: 64px;
  left: 24px;
  display: grid;
  gap: 8px;
  width: min(300px, calc(100% - 48px));
  padding: 14px;
  border: 1px solid var(--color-border-strong);
  border-radius: var(--radius);
  background: var(--color-surface);
}
.popup .badge {
  justify-self: start;
}
.popup-top {
  display: flex;
  justify-content: space-between;
  gap: 8px;
  color: var(--color-primary);
}
.map-legend {
  display: flex;
  flex-wrap: wrap;
  gap: 16px;
  padding: 8px 12px;
  border-radius: var(--radius);
  background: var(--color-surface);
}
.map-legend span {
  display: inline-flex;
  align-items: center;
  gap: 6px;
}
.ln {
  width: 18px;
  height: 4px;
  background: var(--color-primary);
}
.pt {
  width: 10px;
  height: 10px;
  border-radius: 50%;
  background: var(--color-primary-light);
}
.pt.sel {
  background: var(--color-accent);
}
.potential {
  display: inline-grid;
  margin-top: 12px;
  padding: 12px 16px;
  border-radius: var(--radius);
  background: var(--color-primary);
  color: #fff;
  font-size: 20px;
}
.light {
  color: #a9c6d8;
}
.express {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 16px;
  color: var(--color-primary);
}
.express .btn {
  margin-left: auto;
}

@media (max-width: 960px) {
  .layout {
    grid-template-columns: 1fr;
  }
  .layout > section {
    order: -1;
  }
  .popup {
    position: static;
    width: auto;
    margin-top: 12px;
  }
}
</style>
