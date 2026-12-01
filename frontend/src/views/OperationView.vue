<script setup lang="ts">
import { computed, onBeforeUnmount, ref, watch } from 'vue'
import { RouterLink, useRoute } from 'vue-router'
import AppIcon from '@/components/AppIcon.vue'
import CancellationCard from '@/components/CancellationCard.vue'
import IncidentsCard from '@/components/IncidentsCard.vue'
import OfficialSeal from '@/components/OfficialSeal.vue'
import ChatPanel from '@/components/ChatPanel.vue'
import PaymentCard from '@/components/PaymentCard.vue'
import ProofCard from '@/components/ProofCard.vue'
import {
  bookingStatusLabel,
  getBooking,
  getTracking,
  type Booking,
  type BookingStatus,
  type BookingTracking,
} from '@/api/bookings'
import { getBookingPayment, type BookingPayment } from '@/api/payments'
import { useSessionStore } from '@/stores/session'
import { formatKg, formatM3 } from '@/utils/format'
import { formatDateTime, formatTime } from '@/utils/trip'

const props = defineProps<{ id: string }>()
const session = useSessionStore()

const booking = ref<Booking | null>(null)
const tracking = ref<BookingTracking | null>(null)
const payment = ref<BookingPayment | null>(null)
/** Vuelta de Stripe Checkout: `?pago=ok` o `?pago=cancelado`. */
const currentRoute = useRoute()
const returned = computed(() => {
  const value = currentRoute.query.pago
  return typeof value === 'string' ? value : undefined
})
const loading = ref(true)
const error = ref('')

/** Tras cancelar llega la reserva nueva; el pago se vuelve a pedir (puede haber reembolso). */
async function onCancelled(updated: Booking) {
  booking.value = updated
  if (session.orgId) {
    payment.value = await getBookingPayment(session.orgId, updated.id).catch(() => null)
  }
}

/** Mientras el seguimiento está activo, la reserva y la posición se refrescan solas. */
const REFRESH_MS = 30_000
let timer: ReturnType<typeof setInterval> | undefined

async function load(silent = false) {
  if (!silent) loading.value = true
  error.value = ''
  try {
    await session.ensureLoaded()
    const orgId = session.orgId
    booking.value = orgId ? await getBooking(orgId, props.id) : null
    tracking.value = orgId && booking.value ? await getTracking(orgId, props.id) : null
    // Si el cobro falla, la operación se sigue viendo
    payment.value =
      orgId && booking.value ? await getBookingPayment(orgId, props.id).catch(() => null) : null
  } catch (e) {
    if (!silent) booking.value = null
    error.value = e instanceof Error ? e.message : String(e)
  } finally {
    loading.value = false
  }
  clearInterval(timer)
  // También mientras se confirma un pago recién hecho en Stripe
  const confirming = returned.value === 'ok' && payment.value?.status === 'pending'
  timer =
    tracking.value?.state === 'active' || confirming
      ? setInterval(() => load(true), confirming ? 3_000 : REFRESH_MS)
      : undefined
}
watch(
  () => [props.id, session.orgId],
  () => load(),
  { immediate: true },
)
onBeforeUnmount(() => clearInterval(timer))

type StepState = 'done' | 'current' | 'pending'

const ORDER: BookingStatus[] = [
  'confirmed',
  'paid',
  'picked_up',
  'in_transit',
  'delivered',
  'closed',
]

/**
 * Pasos de la operación según el estado de la reserva (E11-3): la recogida y la entrega las
 * registra el conductor con su prueba. «Pagada» sale del pago en Stripe (E9-2), que puede llegar
 * después de la recogida.
 */
const steps = computed(() => {
  const b = booking.value
  if (!b) return []
  const reached = (status: BookingStatus) => ORDER.indexOf(b.status) >= ORDER.indexOf(status)
  const at = (status: BookingStatus) => {
    const event = b.events.find((e) => e.toStatus === status)
    return event ? formatDateTime(event.createdAt) : ''
  }
  const picked = reached('picked_up')
  const delivered = reached('delivered')
  const atPickup = b.pickup?.arrivedAt
  return [
    { label: 'Confirmada', detail: formatDateTime(b.confirmedAt), state: 'done' as StepState },
    paidStep(b.status),
    {
      label: 'Recogida',
      detail: picked
        ? at('picked_up')
        : atPickup
          ? `En muelle desde ${formatDateTime(atPickup)}`
          : 'Pendiente',
      state: (picked ? 'done' : atPickup ? 'current' : 'pending') as StepState,
    },
    {
      label: 'En tránsito',
      detail: picked && !delivered ? 'En curso' : '',
      state: (delivered ? 'done' : picked ? 'current' : 'pending') as StepState,
    },
    {
      label: 'Entregada',
      detail: delivered ? at('delivered') : 'Pendiente',
      state: (delivered ? 'done' : 'pending') as StepState,
    },
  ]
})

function paidStep(status: BookingStatus) {
  const p = payment.value
  const paid = p?.status === 'held' || p?.status === 'released'
  const detail = !p?.paymentsEnabled
    ? 'Cobro fuera de JunCan'
    : paid
      ? formatDateTime(p.heldAt)
      : p.status === 'refunded'
        ? 'Reembolsado'
        : 'Pendiente de pago'
  const state: StepState =
    paid || p?.status === 'refunded'
      ? 'done'
      : p?.paymentsEnabled && status === 'confirmed'
        ? 'current'
        : 'pending'
  return { label: 'Pagada', detail, state }
}

const position = computed(() => tracking.value?.lastPosition ?? null)
const osmLink = computed(() => {
  const p = position.value?.location
  return p
    ? `https://www.openstreetmap.org/?mlat=${p.lat}&mlon=${p.lon}#map=12/${p.lat}/${p.lon}`
    : ''
})
const trackingText = computed(() => {
  const t = tracking.value
  if (!t || t.state === 'none') {
    return 'La posición del camión se verá aquí cuando el conductor active el seguimiento.'
  }
  if (t.state === 'ended') {
    return `Seguimiento finalizado${t.endedAt ? ` a las ${formatTime(t.endedAt)} h` : ''}.`
  }
  return position.value
    ? `Última posición a las ${formatTime(position.value.recordedAt)} h`
    : 'Seguimiento activo; esperando la primera posición del conductor.'
})

const current = computed(() => {
  if (booking.value?.status === 'cancelled') return 'Cancelada'
  const list = steps.value
  return [...list].reverse().find((s) => s.state !== 'pending')?.label ?? ''
})
const counterpart = computed(() =>
  booking.value?.myRole === 'carrier' ? booking.value.shipper : booking.value?.carrier,
)
const route = computed(() =>
  booking.value?.pickup && booking.value.dropoff
    ? `${booking.value.pickup.address} → ${booking.value.dropoff.address}`
    : '',
)
</script>

<template>
  <RouterLink to="/" class="back-link"
    ><AppIcon name="arrow-left" :size="16" /> Volver a Inicio</RouterLink
  >

  <template v-if="!booking">
    <h1>Operación en curso</h1>
    <p v-if="loading" class="muted">Cargando…</p>
    <p v-else-if="error" class="error" role="alert">{{ error }}</p>
    <p v-else class="card muted">No encontramos esta operación.</p>
  </template>

  <template v-else>
    <section class="card head">
      <h1>
        Operación en curso<template v-if="route"> · {{ route }}</template>
        <span class="badge badge-info badge-dot">{{ current }}</span>
      </h1>
      <p class="small muted">
        Reserva {{ bookingStatusLabel[booking.status].toLowerCase() }} el
        {{ formatDateTime(booking.confirmedAt) }} ·
        {{ booking.myRole === 'carrier' ? 'Cargador' : 'Transportista' }}:
        <strong>{{ counterpart?.legalName }}</strong>
      </p>
    </section>

    <ol class="card timeline" aria-label="Estado de la operación">
      <li v-for="(s, i) in steps" :key="s.label" :class="s.state">
        <span class="step-dot">
          <AppIcon
            :name="s.state === 'done' ? 'check' : s.state === 'current' ? 'truck' : 'package'"
            :size="16"
          />
        </span>
        <span class="strong">{{ i + 1 }}. {{ s.label }}</span>
        <span class="small muted">{{ s.detail }}</span>
      </li>
    </ol>

    <div class="layout">
      <section class="card tracking">
        <header class="tracking-head">
          <AppIcon name="navigation" :size="20" />
          <div>
            <p class="strong">
              Seguimiento GPS
              <span v-if="tracking?.state === 'active'" class="live-badge">En directo</span>
            </p>
            <p class="small light" role="status">{{ trackingText }}</p>
          </div>
        </header>
        <div v-if="position" class="position">
          <span>
            <strong
              >{{ position.location.lat.toFixed(4) }},
              {{ position.location.lon.toFixed(4) }}</strong
            >
            <template v-if="position.speedKmh != null"> · {{ position.speedKmh }} km/h</template>
          </span>
          <a :href="osmLink" target="_blank" rel="noopener" class="small">Ver en el mapa</a>
        </div>
        <div class="map" aria-hidden="true">
          <svg viewBox="0 0 400 200">
            <path d="M30 40 L370 170" stroke="var(--color-primary)" stroke-width="4" />
            <circle cx="30" cy="40" r="6" fill="var(--color-primary)" />
            <circle
              cx="370"
              cy="170"
              r="6"
              fill="#fff"
              stroke="var(--color-primary)"
              stroke-width="3"
            />
            <text x="42" y="36">{{ booking.pickup?.address }}</text>
            <text x="230" y="190">{{ booking.dropoff?.address }}</text>
          </svg>
        </div>
        <dl class="facts">
          <div class="panel">
            <dt class="eyebrow">Carga y mercancía</dt>
            <dd>
              {{ booking.shipment.totalPositions }} palés ·
              {{ formatKg(booking.shipment.totalWeightKg) }} ·
              {{ formatM3(Number(booking.shipment.totalVolumeM3)) }}
            </dd>
            <dd v-if="booking.shipment.notes" class="small muted">
              {{ booking.shipment.notes }}
            </dd>
          </div>
          <div class="panel">
            <dt class="eyebrow">Vehículo asignado</dt>
            <dd>{{ booking.trip.vehiclePlate }}</dd>
          </div>
          <div class="panel">
            <dt class="eyebrow">Conductor</dt>
            <dd>{{ booking.trip.driverName ?? 'Sin asignar' }}</dd>
          </div>
          <div v-if="booking.pickup" class="panel">
            <dt class="eyebrow">Recogida</dt>
            <dd>{{ booking.pickup.address }}</dd>
            <dd class="small muted">
              {{ formatDateTime(booking.pickup.windowStart) }} -
              {{ formatDateTime(booking.pickup.windowEnd) }}
            </dd>
          </div>
          <div v-if="booking.dropoff" class="panel">
            <dt class="eyebrow">Entrega</dt>
            <dd>{{ booking.dropoff.address }}</dd>
            <dd class="small muted">
              {{ formatDateTime(booking.dropoff.windowStart) }} -
              {{ formatDateTime(booking.dropoff.windowEnd) }}
            </dd>
          </div>
          <div class="panel">
            <dt class="eyebrow">
              {{ booking.myRole === 'carrier' ? 'Cargador' : 'Transportista' }}
            </dt>
            <dd>{{ counterpart?.legalName }}</dd>
          </div>
        </dl>
      </section>

      <aside class="stack">
        <PaymentCard
          :org-id="session.orgId!"
          :booking-id="booking.id"
          :my-role="booking.myRole"
          :price-cents="booking.priceCents"
          :payment="payment"
          :returned="returned"
        />

        <ChatPanel
          :org-id="session.orgId!"
          :match-id="booking.matchId"
          :title="booking.myRole === 'carrier' ? 'Cargador' : 'Transportista'"
        />

        <IncidentsCard
          :org-id="session.orgId!"
          :booking-id="booking.id"
          :my-role="booking.myRole"
          :incidents="booking.incidents"
          :can-open="booking.status !== 'cancelled' && booking.status !== 'closed'"
          @opened="load(true)"
        />

        <CancellationCard :org-id="session.orgId!" :booking="booking" @changed="onCancelled" />

        <section class="card pod">
          <div class="row">
            <h2>Prueba de entrega</h2>
          </div>
          <div v-if="!booking.proofs.length" class="seal-row">
            <OfficialSeal :size="72" />
            <p class="small muted">
              El conductor registrará las fotos de la carga y la firma del receptor desde la app;
              entonces el albarán quedará sellado por JunCan.
            </p>
          </div>
          <ProofCard
            v-for="p in booking.proofs"
            :key="p.id"
            :org-id="session.orgId!"
            :booking-id="booking.id"
            :proof="p"
          />
        </section>
      </aside>
    </div>
  </template>
</template>

<style scoped>
.head {
  display: flex;
  flex-wrap: wrap;
  justify-content: space-between;
  align-items: center;
  gap: 16px;
  margin-bottom: 16px;
}
.head h1 {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 12px;
  font-size: 24px;
}
.timeline {
  display: grid;
  grid-template-columns: repeat(5, 1fr);
  list-style: none;
  margin: 0 0 16px;
}
.timeline li {
  position: relative;
  display: grid;
  justify-items: center;
  gap: 4px;
  text-align: center;
  font-size: 13px;
  color: var(--color-primary);
}
.timeline li:not(:last-child)::after {
  content: '';
  position: absolute;
  top: 17px;
  left: calc(50% + 24px);
  right: calc(-50% + 24px);
  height: 2px;
  background: var(--color-border);
}
.timeline li.done:not(:last-child)::after {
  background: var(--color-primary-light);
}
.step-dot {
  display: grid;
  place-items: center;
  width: 36px;
  height: 36px;
  border-radius: 50%;
  background: var(--color-surface-alt);
  color: var(--color-text-muted);
}
.done .step-dot {
  background: var(--color-primary-soft);
  color: var(--color-primary-light);
}
.current .step-dot {
  background: var(--color-primary);
  color: #fff;
}
.layout {
  display: grid;
  grid-template-columns: minmax(0, 1fr) 380px;
  gap: 16px;
  align-items: start;
}
.tracking {
  padding: 0;
  overflow: hidden;
}
.tracking-head {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 12px;
  padding: 16px 20px;
  background: var(--color-primary);
  color: #fff;
}
.light {
  color: #a9c6d8;
}
.live-badge {
  margin-left: 8px;
  padding: 2px 8px;
  border-radius: 999px;
  background: var(--color-primary-light);
  font-size: 11px;
  font-weight: 600;
}
.position {
  display: flex;
  flex-wrap: wrap;
  justify-content: space-between;
  gap: 8px;
  padding: 12px 20px;
  border-bottom: 1px solid var(--color-border);
  color: var(--color-primary);
}
.map {
  background: var(--color-surface-alt);
}
.map svg {
  display: block;
  width: 100%;
}
.map text {
  font-size: 11px;
  font-weight: 600;
  fill: var(--color-primary);
}
.facts {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(220px, 1fr));
  gap: 12px;
  margin: 0;
  padding: 20px;
}
.facts dd {
  margin: 4px 0 0;
  font-weight: 600;
  color: var(--color-primary);
}
.pod {
  display: grid;
  gap: 12px;
}
.row {
  display: flex;
  flex-wrap: wrap;
  justify-content: space-between;
  align-items: center;
  gap: 8px;
}
.seal-row {
  display: flex;
  align-items: center;
  gap: 12px;
}

@media (max-width: 960px) {
  .layout {
    grid-template-columns: 1fr;
  }
}
@media (max-width: 640px) {
  .timeline {
    grid-template-columns: 1fr;
    justify-items: start;
  }
  .timeline li {
    grid-template-columns: 36px 1fr;
    justify-items: start;
    text-align: left;
    column-gap: 12px;
  }
  .timeline li .step-dot {
    grid-row: span 2;
  }
  .timeline li:not(:last-child)::after {
    display: none;
  }
}
</style>
