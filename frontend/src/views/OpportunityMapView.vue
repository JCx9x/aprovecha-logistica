<script setup lang="ts">
import { computed, ref } from 'vue'
import { RouterLink } from 'vue-router'
import AppIcon from '@/components/AppIcon.vue'
import OpportunityCard from '@/components/OpportunityCard.vue'
import { activeTrip, opportunities } from '@/demo/data'
import { formatEuros, formatKm } from '@/utils/format'

const windows = ['Hoy', 'Mañana', '48 horas'] as const
const palletRanges = [
  { label: '1-4', min: 1, max: 4 },
  { label: '5-8', min: 5, max: 8 },
  { label: '9-12', min: 9, max: 12 },
  { label: 'Todos', min: 1, max: 33 },
]

const windowSel = ref<(typeof windows)[number]>('Hoy')
const rangeSel = ref(palletRanges.length - 1)
const maxDetourKm = ref(25)

const filtered = computed(() => {
  const r = palletRanges[rangeSel.value]!
  return opportunities.filter(
    (o) => o.pallets >= r.min && o.pallets <= r.max && o.detourM <= maxDetourKm.value * 1000,
  )
})

// Posiciones esquemáticas de las cargas sobre la ruta (coordenadas del SVG).
const markers = [
  { id: 'CO-4820', x: 300, y: 70 },
  { id: 'CO-4821', x: 225, y: 175 },
  { id: 'CO-4822', x: 150, y: 270 },
]
const selectedId = ref<string>('CO-4820')
const selected = computed(() => opportunities.find((o) => o.id === selectedId.value))
const trip = activeTrip
const totalPotential = computed(() => filtered.value.reduce((sum, o) => sum + o.priceCents, 0))
</script>

<template>
  <div class="map-head card">
    <span class="head-icon"><AppIcon name="navigation" :size="20" /></span>
    <div>
      <h1>Mapa de oportunidades de carga</h1>
      <p class="muted small">
        {{ trip.vehicle }} · {{ trip.plate }} · {{ trip.legs[0]!.from }} →
        {{ trip.legs.map((l) => l.to).join(' → ') }}
      </p>
    </div>
    <span class="badge badge-free badge-dot"
      >{{ trip.legs[0]!.freePallets }} palés libres en el tramo actual</span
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
          Ventana temporal
          <div class="segmented" role="group" aria-label="Ventana temporal">
            <button
              v-for="w in windows"
              :key="w"
              type="button"
              :aria-pressed="windowSel === w"
              @click="windowSel = w"
            >
              {{ w }}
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
          <input v-model.number="maxDetourKm" type="range" min="5" max="60" />
        </label>
      </section>

      <OpportunityCard v-for="o in filtered" :key="o.id" :opportunity="o" compact />
      <p v-if="filtered.length === 0" class="card muted">
        No hay cargas con esos criterios. Amplía el desvío o el hueco.
      </p>
    </aside>

    <section class="stack">
      <div class="map card">
        <p class="gps small">
          <span class="live" aria-hidden="true" /> GPS activo · A-4 P.K. 194 · 88 km/h
        </p>
        <svg
          viewBox="0 0 420 340"
          role="img"
          aria-label="Ruta esquemática con las cargas compatibles"
        >
          <path
            d="M330 20 L300 70 L260 130 L225 175 L190 220 L150 270 L110 330"
            fill="none"
            stroke="var(--color-primary)"
            stroke-width="5"
            stroke-linecap="round"
          />
          <circle cx="330" cy="20" r="6" fill="var(--color-primary)" />
          <g v-for="m in markers" :key="m.id">
            <circle
              :cx="m.x"
              :cy="m.y"
              r="9"
              :fill="selectedId === m.id ? 'var(--color-accent)' : 'var(--color-primary-light)'"
              stroke="#fff"
              stroke-width="3"
              class="marker"
              tabindex="0"
              role="button"
              :aria-label="`Ver carga ${m.id}`"
              @click="selectedId = m.id"
              @keydown.enter="selectedId = m.id"
            />
          </g>
          <text x="345" y="24" class="map-label">Albacete</text>
          <text x="240" y="178" class="map-label">Córdoba</text>
          <text x="165" y="274" class="map-label">Sevilla</text>
          <text x="125" y="334" class="map-label">Cádiz</text>
        </svg>
        <div v-if="selected" class="popup">
          <span class="badge badge-warning">Carga sugerida</span>
          <p class="popup-top">
            <strong>{{ selected.origin }} → {{ selected.destination }}</strong>
            <strong>{{ formatEuros(selected.priceCents) }}</strong>
          </p>
          <p class="small muted">
            +{{ formatKm(selected.detourM) }} desvío · {{ selected.pallets }} palés ·
            {{ selected.window }}
          </p>
          <RouterLink :to="`/coincidencias/${selected.id}`" class="btn btn-primary btn-block">
            Aceptar y añadir a ruta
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
      <div class="card express">
        <AppIcon name="shield" :size="22" />
        <div>
          <h3>Aceptación exprés sin desvío documental</h3>
          <p class="muted small">
            e-CMR generado automáticamente al confirmar cualquier carga en el mapa.
          </p>
        </div>
        <RouterLink to="/viajes/demo" class="btn btn-secondary">Optimizar paradas</RouterLink>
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
