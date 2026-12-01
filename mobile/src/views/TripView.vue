<script setup lang="ts">
import { computed, ref } from 'vue'
import { RouterLink } from 'vue-router'
import AppIcon, { type IconName } from '@web/components/AppIcon.vue'
import CapacityBar from '@web/components/CapacityBar.vue'
import TrailerGrid from '@web/components/TrailerGrid.vue'
import { DEFAULT_PALLET_POSITIONS, useTrip } from '@web/composables/useTrip'
import { tripStatusLabel, type TripStop } from '@web/api/trips'
import { useSessionStore } from '@web/stores/session'
import { formatDateTime, formatTime, legViews, nextStop, trailerSlots } from '@web/utils/trip'
import { registerPushDevice } from '@web/api/notifications'
import { pushPlatform, registerPush, type PushStatus } from '@/native/push'
import { stopActivity } from '@/stop-activity'

const session = useSessionStore()
// TODO(E1-5): el viaje asignado al conductor cuando haya login; hoy, el activo de la empresa.
const { trip, vehicle, loading, error } = useTrip()

const total = computed(() => vehicle.value?.palletPositions ?? DEFAULT_PALLET_POSITIONS)
const legs = computed(() => (trip.value ? legViews(trip.value) : []))
const leg = computed(() => legs.value.find((l) => l.state === 'in_transit') ?? legs.value[0])
const slots = computed(() =>
  trip.value && leg.value ? trailerSlots(trip.value, leg.value.idx, total.value) : [],
)
const free = computed(() => leg.value?.freePositions ?? total.value)
const next = computed(() => (trip.value ? nextStop(trip.value) : undefined))

const stopIcon = (s: TripStop): IconName =>
  s.kind === 'destination' ? 'building' : s.kind === 'pickup' ? 'package' : 'map-pin'
const stops = computed(() => {
  const t = trip.value
  if (!t) return []
  return t.stops
    .slice(1)
    .filter((s) => !s.arrivedAt)
    .map((s, i) => ({
      id: s.id,
      place: s.address,
      detail: stopActivity(t, s),
      time: s.windowStart ? formatTime(s.windowStart) : 'Sin hora',
      state: s.kind === 'destination' ? 'Final de ruta' : i === 0 ? 'Siguiente' : 'Programada',
      icon: stopIcon(s),
    }))
})

// --- Avisos push (E10-2). TODO: enviar el token a la API cuando exista el endpoint.
const pushStatus = ref<PushStatus | null>(null)
async function enablePush() {
  // E10-2: el backend guarda el token y manda ahí los avisos (ofertas, reservas, mensajes…)
  pushStatus.value = await registerPush((token) =>
    registerPushDevice(token, pushPlatform()).catch((e) =>
      console.error('No se pudo guardar el token push', e),
    ),
  )
}
const pushMessages: Record<PushStatus, string> = {
  granted: 'Avisos activados.',
  denied: 'Has rechazado los avisos. Puedes activarlos en los ajustes del teléfono.',
  unavailable: 'Los avisos todavía no están disponibles en esta versión.',
}
</script>

<template>
  <section v-if="trip" class="card vehicle">
    <div class="vehicle-head">
      <span class="plate">{{ vehicle?.plate ?? 'Sin matrícula' }}</span>
      <h1>{{ trip.stops[0]?.address }} → {{ trip.stops[trip.stops.length - 1]?.address }}</h1>
      <span class="badge badge-info badge-dot">{{ tripStatusLabel[trip.status] }}</span>
    </div>
    <p class="panel route">
      <AppIcon name="calendar" :size="16" />
      <strong>Salida {{ formatDateTime(trip.departureAt) }}</strong>
      <span class="muted small route-km">{{ trip.stops.length }} paradas</span>
    </p>
    <p class="cap-title small">
      <span>Capacidad en semirremolque</span>
      <strong class="free-text">{{ free }} / {{ total }} libres</strong>
    </p>
    <TrailerGrid :slots="slots" compact />
    <p class="legend small">
      <span><i class="sw occ" /> {{ total - free }} ocupados</span>
      <span class="free-text"><i class="sw free" /> {{ free }} libres</span>
    </p>
  </section>
  <section v-else class="card stack-sm">
    <h1>Mi viaje</h1>
    <p v-if="loading" class="muted">Cargando…</p>
    <p v-else-if="error" class="error" role="alert">{{ error }}</p>
    <p v-else-if="!session.org" class="muted">
      No hay ninguna empresa dada de alta. Pide a tu oficina de tráfico que te dé acceso.
    </p>
    <p v-else class="muted">
      {{ session.org.legalName }} no tiene viajes en ruta ni publicados ahora mismo.
    </p>
  </section>

  <RouterLink v-if="next" to="/entrega" class="next card">
    <span class="next-icon"><AppIcon name="navigation" :size="20" /></span>
    <span>
      <span class="eyebrow"
        >Siguiente parada{{ next.windowStart ? ` · ${formatTime(next.windowStart)} h` : '' }}</span
      >
      <strong class="next-place">{{ next.address }}</strong>
      <span class="small muted">{{ trip ? stopActivity(trip, next) : '' }}</span>
    </span>
    <AppIcon name="arrow-right" />
  </RouterLink>

  <section v-if="legs.length" class="card stack-sm">
    <h2>Capacidad por tramo</h2>
    <CapacityBar
      v-for="l in legs"
      :key="l.idx"
      :label="`${l.from.address} → ${l.to.address}`"
      :free="l.freePositions"
      :total="total"
    />
  </section>

  <section v-if="stops.length" class="stack-sm">
    <h2>Próximas paradas</h2>
    <article v-for="s in stops" :key="s.id" class="card stop">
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

  <section v-if="session.organizations.length > 1" class="card stack-sm">
    <h2>Empresa</h2>
    <label class="field"
      >Trabajas para
      <select
        :value="session.orgId ?? ''"
        @change="session.select(($event.target as HTMLSelectElement).value)"
      >
        <option v-for="o in session.organizations" :key="o.id" :value="o.id">
          {{ o.legalName }}
        </option>
      </select>
    </label>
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
