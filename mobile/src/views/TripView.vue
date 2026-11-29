<script setup lang="ts">
import { ref } from 'vue'
import { RouterLink } from 'vue-router'
import AppIcon from '@web/components/AppIcon.vue'
import CapacityBar from '@web/components/CapacityBar.vue'
import TrailerGrid from '@web/components/TrailerGrid.vue'
import { activeTrip, TRAILER_PALLETS, trailerSlots } from '@web/demo/data'

import { registerPush, type PushStatus } from '@/native/push'

// Datos de ejemplo hasta conectar la API de viajes (historia E1-5).
const trip = activeTrip
const leg = trip.legs[0]!
const occupied = TRAILER_PALLETS - leg.freePallets
const stops = [
  {
    place: 'Valdepeñas',
    detail: 'Pol. Ind. Entrecaminos · Recogida 4 palés',
    time: '11:30',
    state: 'Siguiente',
    icon: 'package',
  },
  {
    place: 'Córdoba',
    detail: 'Pol. Ind. Las Quemadas · Entrega',
    time: '15:15',
    state: 'Estimado',
    icon: 'map-pin',
  },
  {
    place: 'Cádiz (Puerto)',
    detail: 'Zona Franca · Descarga final',
    time: '19:40',
    state: 'Final de ruta',
    icon: 'building',
  },
] as const

// --- Avisos push (E10-2). TODO: enviar el token a la API cuando exista el endpoint.
const pushStatus = ref<PushStatus | null>(null)

async function enablePush() {
  pushStatus.value = await registerPush((token) => console.info('Token push', token))
}

const pushMessages: Record<PushStatus, string> = {
  granted: 'Avisos activados.',
  denied: 'Has rechazado los avisos. Puedes activarlos en los ajustes del teléfono.',
  unavailable: 'Los avisos todavía no están disponibles en esta versión.',
}
</script>

<template>
  <section class="card vehicle">
    <div class="vehicle-head">
      <span class="plate">{{ trip.plate }}</span>
      <h1>{{ trip.vehicle }}</h1>
      <span class="badge badge-info badge-dot">En ruta</span>
    </div>
    <p class="panel route">
      <AppIcon name="map-pin" :size="16" />
      <strong>{{ trip.legs[0]!.from }}</strong>
      <AppIcon name="arrow-right" :size="14" />
      <strong>{{ trip.legs[trip.legs.length - 1]!.to }}</strong>
      <span class="muted small route-km">A-4 · km 198</span>
    </p>
    <p class="cap-title small">
      <span>Capacidad en semirremolque</span>
      <strong class="free-text">{{ leg.freePallets }} / {{ TRAILER_PALLETS }} libres</strong>
    </p>
    <TrailerGrid :slots="trailerSlots" compact />
    <p class="legend small">
      <span><i class="sw occ" /> {{ occupied }} ocupados</span>
      <span class="free-text"><i class="sw free" /> {{ leg.freePallets }} libres</span>
    </p>
  </section>

  <RouterLink to="/entrega" class="next card">
    <span class="next-icon"><AppIcon name="navigation" :size="20" /></span>
    <span>
      <span class="eyebrow">Siguiente parada · {{ stops[0].time }} h</span>
      <strong class="next-place">Recogida: {{ stops[0].place }}</strong>
      <span class="small muted">{{ stops[0].detail }}</span>
    </span>
    <AppIcon name="arrow-right" />
  </RouterLink>

  <section class="card stack-sm">
    <h2>Capacidad por tramo</h2>
    <CapacityBar
      v-for="l in trip.legs"
      :key="l.from"
      :label="`${l.from} → ${l.to}`"
      :free="l.freePallets"
      :total="TRAILER_PALLETS"
    />
  </section>

  <section class="stack-sm">
    <h2>Próximas paradas</h2>
    <article v-for="s in stops" :key="s.place" class="card stop">
      <span class="stop-icon"><AppIcon :name="s.icon" :size="18" /></span>
      <div class="stop-text">
        <strong>{{ s.place }}</strong>
        <span class="small muted">{{ s.detail }}</span>
      </div>
      <div class="stop-time">
        <strong>{{ s.time }}</strong>
        <span class="small muted">{{ s.state }}</span>
      </div>
    </article>
  </section>

  <section class="card stack-sm">
    <h2>Avisos</h2>
    <p v-if="pushStatus" class="muted" role="status">{{ pushMessages[pushStatus] }}</p>
    <template v-else>
      <p class="muted small">Te avisamos de nuevas cargas en tu ruta y cambios en las paradas.</p>
      <button class="btn btn-block" type="button" @click="enablePush">Activar avisos</button>
    </template>
  </section>
</template>

<style scoped>
h1 {
  font-size: 18px;
}
h2 {
  font-size: 16px;
}
.vehicle {
  display: grid;
  gap: 12px;
}
.vehicle-head {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
}
.vehicle-head .badge {
  margin-left: auto;
}
.plate {
  padding: 2px 8px;
  border-radius: var(--radius-sm);
  background: var(--color-primary);
  color: #fff;
  font-size: 13px;
  font-weight: 600;
  letter-spacing: 0.04em;
}
.route {
  display: flex;
  align-items: center;
  gap: 6px;
  color: var(--color-primary);
}
.route-km {
  margin-left: auto;
}
.cap-title,
.legend {
  display: flex;
  justify-content: space-between;
}
.legend span {
  display: inline-flex;
  align-items: center;
  gap: 6px;
}
.sw {
  display: inline-block;
  width: 10px;
  height: 10px;
  border-radius: 50%;
}
.sw.occ {
  background: var(--color-occupied);
}
.sw.free {
  background: var(--color-free);
}
.next {
  display: flex;
  align-items: center;
  gap: 12px;
  background: var(--color-primary-soft);
  border-color: transparent;
  color: var(--color-primary);
  text-decoration: none;
}
.next > span:nth-child(2) {
  display: grid;
  flex: 1;
}
.next-place {
  font-size: 16px;
}
.next-icon,
.stop-icon {
  display: inline-grid;
  place-items: center;
  flex-shrink: 0;
  width: 40px;
  height: 40px;
  border-radius: var(--radius);
  background: var(--color-surface);
  color: var(--color-primary);
}
.stop-icon {
  background: var(--color-surface-alt);
}
.stack-sm {
  display: grid;
  gap: 12px;
}
.stop {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 12px 16px;
}
.stop-text {
  display: grid;
  flex: 1;
  color: var(--color-primary);
}
.stop-time {
  display: grid;
  justify-items: end;
  color: var(--color-primary);
}
</style>
