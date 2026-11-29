<script setup lang="ts">
import { computed, ref } from 'vue'
import { RouterLink } from 'vue-router'
import AppIcon from '@/components/AppIcon.vue'
import {
  activeTrip,
  confirmedLoads,
  legStatusLabel,
  opportunities,
  TRAILER_PALLETS,
  trailerSlots,
} from '@/demo/data'
import { formatDuration, formatEuros, formatKg, formatKm, formatM3 } from '@/utils/format'

const trip = activeTrip
const selectedLeg = ref(0)
const leg = computed(() => trip.legs[selectedLeg.value]!)

// La maqueta solo detalla la estiba del tramo 1; para el resto se marcan libres las últimas
// posiciones según la capacidad del tramo.
const slots = computed(() => {
  const occupiedCount = TRAILER_PALLETS - leg.value.freePallets
  return trailerSlots.map((s, i) => ({
    ...s,
    load: i < occupiedCount ? (s.load ?? 'FL-874') : null,
  }))
})
const freePct = computed(() =>
  ((leg.value.freePallets / TRAILER_PALLETS) * 100).toLocaleString('es-ES', {
    maximumFractionDigits: 1,
  }),
)

const totals = computed(() => ({
  distanceM: trip.legs.reduce((sum, l) => sum + l.distanceM, 0),
  potentialCents: trip.legs.reduce((sum, l) => sum + l.potentialCents, 0),
}))
</script>

<template>
  <nav class="crumbs small" aria-label="Ruta de navegación">
    <RouterLink to="/" class="back-link"
      ><AppIcon name="arrow-left" :size="16" /> Volver a Inicio</RouterLink
    >
    <span class="muted">/ Viaje #{{ trip.ref }}</span>
  </nav>
  <div class="page-head">
    <div>
      <h1>
        Detalle del viaje · {{ trip.legs[0]!.from }} → {{ trip.legs[trip.legs.length - 1]!.to }}
        <span class="badge badge-info badge-dot">En ruta</span>
      </h1>
      <p class="muted">
        {{ trip.vehicle }} · Matrícula <strong>{{ trip.plate }}</strong> · Conductor:
        <strong>{{ trip.driver }}</strong> · Salida: {{ trip.departure }} h
      </p>
    </div>
    <div class="head-actions">
      <button class="btn" type="button"><AppIcon name="route" :size="16" /> Gestionar ruta</button>
      <RouterLink to="/mapa" class="btn btn-primary">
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
        v-for="(l, i) in trip.legs"
        :key="l.from"
        role="tab"
        type="button"
        class="leg"
        :aria-selected="selectedLeg === i"
        @click="selectedLeg = i"
      >
        <span class="leg-top">
          <span class="eyebrow">Tramo {{ i + 1 }} · {{ legStatusLabel[l.status] }}</span>
          <span class="badge badge-free">{{ l.freePallets }} palés libres</span>
        </span>
        <span class="strong leg-route">{{ l.from }} → {{ l.to }}</span>
        <span class="leg-bottom small">
          <span class="muted"
            >{{ formatKm(l.distanceM) }} · {{ formatDuration(l.durationMin) }}</span
          >
          <span class="strong">+{{ formatEuros(l.potentialCents) }} potencial</span>
        </span>
      </button>
    </div>
  </section>

  <section class="card block">
    <div class="block-head">
      <div>
        <h2>Planta de estiba · Semirremolque de lona 13,60 m</h2>
        <p class="muted small">
          Tramo {{ leg.from }} → {{ leg.to }} ({{ leg.freePallets }} palés libres /
          {{ TRAILER_PALLETS - leg.freePallets }} ocupados)
        </p>
      </div>
      <div class="dims small">
        <span class="tag">L: 13,60 m</span><span class="tag">A: 2,45 m</span
        ><span class="tag">H: 2,70 m</span>
        <span class="badge badge-info">Carga disponible: {{ formatKg(leg.freeKg) }}</span>
      </div>
    </div>
    <div class="legend panel small">
      <span
        ><i class="sw free" /> Capacidad libre:
        <strong>{{ leg.freePallets }} palés ({{ freePct }} %)</strong></span
      >
      <span
        ><i class="sw occ" /> Capacidad ocupada:
        <strong>{{ TRAILER_PALLETS - leg.freePallets }} palés</strong></span
      >
    </div>
    <div class="trailer-wrap">
      <div class="cab" aria-hidden="true">Cabina</div>
      <ol class="trailer" aria-label="Posiciones de palé del tráiler, de cabina a puertas">
        <li v-for="s in slots" :key="s.n" class="slot" :class="s.load ? 'occ' : 'free'">
          <span class="slot-n">#{{ s.n }}</span>
          <span class="slot-label">{{ s.load ?? 'Libre' }}</span>
        </li>
      </ol>
      <div class="doors" aria-hidden="true">Portón</div>
    </div>
  </section>

  <section class="card block flush">
    <div class="block-head padded">
      <div>
        <h2>Balance técnico y económico por tramo</h2>
        <p class="muted small">Espacio libre y rentabilidad adicional por tramo</p>
      </div>
      <span class="badge badge-info"
        >Potencial total: +{{ formatEuros(totals.potentialCents) }}</span
      >
    </div>
    <div class="table-wrap">
      <table class="table">
        <thead>
          <tr>
            <th>Tramo</th>
            <th>Distancia y tiempo</th>
            <th>Palés libres</th>
            <th class="num">Peso libre</th>
            <th class="num">Volumen libre</th>
            <th class="num">M. lineales</th>
            <th class="num">Potencial extra</th>
            <th>Estado</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="l in trip.legs" :key="l.from">
            <td class="strong">{{ l.from }} → {{ l.to }}</td>
            <td>{{ formatKm(l.distanceM) }} · {{ formatDuration(l.durationMin) }}</td>
            <td>
              <span class="badge badge-free">{{ l.freePallets }} palés libres</span>
            </td>
            <td class="num">{{ formatKg(l.freeKg) }}</td>
            <td class="num">{{ formatM3(l.freeM3) }}</td>
            <td class="num">{{ l.freeLinearM.toLocaleString('es-ES') }} m</td>
            <td class="num strong">+{{ formatEuros(l.potentialCents) }}</td>
            <td>
              <span class="badge" :class="{ 'badge-info': l.status === 'in_transit' }">{{
                legStatusLabel[l.status]
              }}</span>
            </td>
          </tr>
        </tbody>
        <tfoot>
          <tr>
            <td class="strong">Totales ruta ({{ formatKm(totals.distanceM) }})</td>
            <td colspan="5"></td>
            <td class="num strong">+{{ formatEuros(totals.potentialCents) }}</td>
            <td>{{ trip.legs.length }} tramos</td>
          </tr>
        </tfoot>
      </table>
    </div>
  </section>

  <div class="layout">
    <section class="stack">
      <h2 class="eyebrow-title">
        <AppIcon name="layers" /> Manifiesto de cargas confirmadas ({{ confirmedLoads.length }})
      </h2>
      <article v-for="load in confirmedLoads" :key="load.ref" class="card manifest">
        <div class="manifest-head">
          <div>
            <p class="small">
              <span class="tag dark">Carga #{{ load.ref }}</span>
              <span class="muted load-status">{{ load.status }}</span>
            </p>
            <h3>{{ load.route }}</h3>
          </div>
          <div class="right">
            <p class="strong">{{ load.pallets }} palés</p>
            <p class="muted small">{{ formatKg(load.weightKg) }}</p>
          </div>
        </div>
        <div class="panel manifest-body small">
          <div>
            <p class="eyebrow">Mercancía y requisitos</p>
            <p>{{ load.goods }}</p>
          </div>
          <div>
            <p class="eyebrow">Hitos operativos</p>
            <p v-for="m in load.milestones" :key="m.label" :class="{ muted: !m.done }">
              <AppIcon :name="m.done ? 'check' : 'arrow-right'" :size="14" /> {{ m.label }}
            </p>
          </div>
        </div>
        <div class="manifest-foot small">
          <span
            >Cargador: <strong>{{ load.shipper }}</strong></span
          >
          <button class="btn" type="button"><AppIcon name="file" :size="16" /> Ver albarán</button>
        </div>
      </article>
    </section>

    <aside class="stack">
      <h2 class="eyebrow-title"><AppIcon name="euro" /> Monetizar huecos libres</h2>
      <section class="monetize">
        <span class="badge badge-warning">Oportunidad inmediata</span>
        <h3>{{ leg.freePallets }} palés libres en el tramo actual</h3>
        <p class="small light">
          Hay {{ opportunities.length }} cargadores con ofertas compatibles en tu corredor.
        </p>
        <RouterLink
          v-for="o in opportunities.slice(0, 2)"
          :key="o.id"
          :to="`/coincidencias/${o.id}`"
          class="mini-offer"
        >
          <span class="mini-top">
            <span class="small strong link-color">{{ o.origin }} → {{ o.destination }}</span>
            <strong>+{{ formatEuros(o.priceCents) }}</strong>
          </span>
          <span class="small">{{ o.pallets }} palés · {{ formatKg(o.weightKg) }}</span>
          <span class="small muted">Desvío: {{ formatKm(o.detourM) }} ({{ o.detourMin }} min)</span>
        </RouterLink>
        <RouterLink to="/mapa" class="btn btn-secondary btn-block">
          <AppIcon name="search" :size="16" /> Buscar cargas para huecos libres
        </RouterLink>
      </section>
      <section class="card">
        <p class="eyebrow">Telemetría y conductor</p>
        <p class="strong">{{ trip.driver }}</p>
        <p class="muted small">{{ trip.vehicle }}</p>
        <dl class="telemetry small">
          <dt>Consumo medio</dt>
          <dd>29,4 l / 100 km</dd>
          <dt>Velocidad crucero</dt>
          <dd>88 km/h</dd>
        </dl>
      </section>
    </aside>
  </div>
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
.trailer-wrap {
  display: grid;
  grid-template-columns: 40px minmax(0, 1fr) 40px;
  gap: 8px;
  align-items: stretch;
  padding: 16px;
  border-radius: var(--radius);
  background: var(--color-surface-alt);
  overflow-x: auto;
}
.cab,
.doors {
  display: grid;
  place-items: center;
  writing-mode: vertical-rl;
  transform: rotate(180deg);
  border-radius: var(--radius);
  font-size: 11px;
  font-weight: 700;
  letter-spacing: 0.08em;
  text-transform: uppercase;
}
.cab {
  background: var(--color-primary);
  color: #fff;
}
.doors {
  background: var(--color-surface);
  color: var(--color-text-muted);
  border: 1px solid var(--color-border);
}
.trailer {
  display: grid;
  grid-template-rows: repeat(3, 1fr);
  grid-auto-flow: column;
  grid-auto-columns: minmax(56px, 1fr);
  gap: 6px;
  list-style: none;
  margin: 0;
  padding: 10px;
  border: 1px solid var(--color-border-strong);
  border-radius: var(--radius);
  background: var(--color-surface);
}
.slot {
  display: grid;
  gap: 2px;
  padding: 6px;
  border-radius: 6px;
  font-size: 11px;
  color: #fff;
  min-height: 52px;
}
.slot.occ {
  background: var(--color-occupied);
}
.slot.free {
  background: var(--color-free);
  font-weight: 700;
}
.slot-n {
  opacity: 0.85;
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
