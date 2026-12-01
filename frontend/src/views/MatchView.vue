<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { RouterLink, useRoute } from 'vue-router'
import AppIcon from '@/components/AppIcon.vue'
import PriceEstimateCard from '@/components/PriceEstimateCard.vue'
import { DEFAULT_PALLET_POSITIONS, useTrip } from '@/composables/useTrip'
import {
  getPriceEstimate,
  listShipmentMatches,
  listTripMatches,
  matchStatusLabel,
  type Match,
  type PriceEstimate,
} from '@/api/matches'
import { listBookings } from '@/api/bookings'
import {
  acceptOffer,
  listOffers,
  makeOffer,
  offerStatusLabel,
  rejectOffer,
  withdrawOffer,
  type Offer,
} from '@/api/offers'
import { tripStatusLabel } from '@/api/trips'
import { useSessionStore } from '@/stores/session'
import { formatEuros, formatKg, formatKm, formatM3 } from '@/utils/format'
import { formatDateTime, legViews } from '@/utils/trip'

const props = defineProps<{ id: string }>()
const route = useRoute()
const session = useSessionStore()

// La API no tiene aún GET de una coincidencia: se busca en las del viaje (transportista) o en
// las de la mercancía (cargador) que llegan en la URL.
const tripId = computed(() => (route.query.viaje as string | undefined) || undefined)
const shipmentId = computed(() => (route.query.envio as string | undefined) || undefined)
const side = computed(() => (tripId.value ? 'carrier' : 'shipper'))

const { trip, vehicle } = useTrip(tripId)
const match = ref<Match | null>(null)
const loading = ref(true)
const error = ref('')

async function load() {
  loading.value = true
  error.value = ''
  try {
    await session.ensureLoaded()
    const orgId = session.orgId
    let list: Match[] = []
    if (orgId && tripId.value) list = await listTripMatches(orgId, tripId.value)
    else if (orgId && shipmentId.value) list = await listShipmentMatches(orgId, shipmentId.value)
    match.value = list.find((m) => m.id === props.id) ?? null
  } catch (e) {
    error.value = e instanceof Error ? e.message : String(e)
  } finally {
    loading.value = false
  }
}
watch(() => [props.id, tripId.value, shipmentId.value, session.orgId], load, { immediate: true })

const shipment = computed(() => match.value?.shipment)
const total = computed(() => vehicle.value?.palletPositions ?? DEFAULT_PALLET_POSITIONS)
const affectedLegs = computed(() =>
  trip.value && match.value
    ? legViews(trip.value).filter(
        (l) => l.idx >= match.value!.fromLegIdx && l.idx <= match.value!.toLegIdx,
      )
    : [],
)
const legLabel = computed(() => {
  const legs = affectedLegs.value
  if (legs.length) return `${legs[0]!.from.address} → ${legs[legs.length - 1]!.to.address}`
  const m = match.value
  return m ? `Tramos ${m.fromLegIdx + 1}-${m.toLegIdx + 1}` : ''
})
/** Capacidad libre garantizada: el mínimo de los tramos afectados. */
const freePallets = computed(() =>
  affectedLegs.value.length ? Math.min(...affectedLegs.value.map((l) => l.freePositions)) : 0,
)
const freeKg = computed(() =>
  affectedLegs.value.length ? Math.min(...affectedLegs.value.map((l) => l.freeWeightKg)) : 0,
)
const pallets = computed(() => shipment.value?.totalPositions ?? 0)
const price = computed(() => shipment.value?.targetPriceCents ?? null)

const offers = ref<Offer[]>([])
/** Reserva que nació al aceptar (E9), para enlazar con «Operación en curso». */
const bookingId = ref<string | null>(null)
async function loadOffers() {
  const orgId = session.orgId
  offers.value = orgId && match.value ? await listOffers(orgId, match.value.id) : []
  bookingId.value =
    orgId && match.value?.status === 'accepted'
      ? ((await listBookings(orgId, { matchId: match.value.id }))[0]?.id ?? null)
      : null
}
watch(match, () => loadOffers().catch((e) => (actionError.value = errorText(e))))

/** Precio recomendado (E8-1); si falla, la negociación sigue sin él. */
const estimate = ref<PriceEstimate | null>(null)
watch(match, async (m) => {
  const orgId = session.orgId
  estimate.value = orgId && m ? await getPriceEstimate(orgId, m.id).catch(() => null) : null
})

const pending = computed(() => offers.value.find((o) => o.status === 'pending'))
const theirPending = computed(() =>
  pending.value && !pending.value.madeByMe ? pending.value : null,
)
const myPending = computed(() => (pending.value?.madeByMe ? pending.value : null))
const acceptedOffer = computed(() => offers.value.find((o) => o.status === 'accepted'))
const closed = computed(() =>
  ['accepted', 'rejected', 'expired'].includes(match.value?.status ?? ''),
)
const otherParty = computed(() => (side.value === 'carrier' ? 'cargador' : 'transportista'))
const history = computed(() => [...offers.value].reverse())

/**
 * Importe de referencia: la oferta pendiente de la otra parte, el precio recomendado o el precio
 * orientativo del cargador.
 */
const reference = computed(
  () => theirPending.value?.amountCents ?? estimate.value?.recommendedCents ?? price.value,
)
const counterEuros = ref<number | null>(null)
watch(reference, (p) => (counterEuros.value = p != null ? p / 100 : null), { immediate: true })
const suggestions = computed(() => {
  const base = reference.value != null ? reference.value / 100 : null
  return base != null ? [base - 20, base, base + 20].filter((v) => v > 0) : []
})
const note = ref('')

const busy = ref(false)
const actionError = ref('')
const confirming = ref(false)

function errorText(e: unknown) {
  return e instanceof Error ? e.message : String(e)
}

async function run(action: (orgId: string, matchId: string) => Promise<unknown>) {
  const orgId = session.orgId
  if (!orgId || !match.value || busy.value) return
  busy.value = true
  actionError.value = ''
  try {
    await action(orgId, match.value.id)
    note.value = ''
    confirming.value = false
    // La coincidencia cambia de estado con la primera oferta y al aceptar
    await load()
  } catch (e) {
    actionError.value = errorText(e)
  } finally {
    busy.value = false
  }
}

function sendOffer() {
  const euros = counterEuros.value
  if (euros == null || !(euros > 0)) {
    actionError.value = 'Indica un importe mayor que cero.'
    return
  }
  const conditions = note.value.trim()
  return run((orgId, matchId) =>
    makeOffer(orgId, matchId, {
      amountCents: Math.round(euros * 100),
      ...(conditions ? { conditions } : {}),
    }),
  )
}

function accept() {
  const offer = theirPending.value
  if (!offer) return
  if (!confirming.value) {
    confirming.value = true
    return
  }
  return run((orgId, matchId) => acceptOffer(orgId, matchId, offer.id))
}

function reject() {
  const offer = theirPending.value
  if (offer) return run((orgId, matchId) => rejectOffer(orgId, matchId, offer.id))
}

function withdraw() {
  const offer = myPending.value
  if (offer) return run((orgId, matchId) => withdrawOffer(orgId, matchId, offer.id))
}
</script>

<template>
  <RouterLink
    :to="side === 'carrier' ? `/mapa?viaje=${tripId}` : `/envios?id=${shipmentId}`"
    class="back-link"
    ><AppIcon name="arrow-left" :size="16" />
    {{ side === 'carrier' ? 'Volver al mapa de oportunidades' : 'Volver a Mis envíos' }}</RouterLink
  >

  <template v-if="!match || !shipment">
    <h1>Coincidencia</h1>
    <p v-if="loading" class="muted">Cargando…</p>
    <p v-else-if="error" class="error" role="alert">{{ error }}</p>
    <p v-else class="card muted">
      No encontramos esta coincidencia. Ábrela desde el mapa, el detalle del viaje o Mis envíos.
    </p>
  </template>

  <template v-else>
    <section class="card head">
      <div>
        <h1>Coincidencia · {{ shipment.pickupAddress }} → {{ shipment.dropoffAddress }}</h1>
        <p class="badges">
          <span
            class="badge badge-dot"
            :class="match.status === 'accepted' ? 'badge-info' : 'badge-warning'"
            >{{ matchStatusLabel[match.status] }}</span
          >
          <span class="badge badge-info">Coincidencia {{ Math.round(Number(match.score)) }} %</span>
        </p>
        <p class="muted small">
          <AppIcon name="truck" :size="14" /> Transportista:
          <strong>{{
            side === 'carrier' ? session.org?.legalName : 'Transportista de JunCan'
          }}</strong>
          · <AppIcon name="building" :size="14" /> Cargador:
          <strong>{{ side === 'shipper' ? session.org?.legalName : 'Cargador de JunCan' }}</strong>
          <span> (los datos de contacto se comparten al reservar)</span>
        </p>
      </div>
    </section>

    <div class="layout">
      <div class="stack">
        <div class="two-cols">
          <section class="card summary">
            <h2>
              <AppIcon name="truck" /> {{ side === 'carrier' ? 'Tu camión' : 'Camión propuesto' }}
            </h2>
            <p class="muted small">
              {{ match.trip.originAddress }} → {{ match.trip.destinationAddress }} ·
              {{ tripStatusLabel[match.trip.status] }}
            </p>
            <dl class="kv small">
              <dt>Salida</dt>
              <dd>{{ formatDateTime(match.trip.departureAt) }}</dd>
              <dt>Tramo afectado</dt>
              <dd class="link-color">{{ legLabel }}</dd>
              <template v-if="side === 'carrier' && affectedLegs.length">
                <dt>Peso disponible</dt>
                <dd>{{ formatKg(freeKg) }}</dd>
              </template>
            </dl>
            <div v-if="side === 'carrier' && affectedLegs.length" class="panel small">
              <p class="cap-head">
                <span>Capacidad en semirremolque</span>
                <strong>{{ freePallets }} / {{ total }} libres</strong>
              </p>
              <div class="cap-bar" aria-hidden="true">
                <span class="occ" :style="{ flex: total - freePallets }" />
                <span class="this" :style="{ flex: pallets }" />
                <span class="free" :style="{ flex: Math.max(0, freePallets - pallets) }" />
              </div>
              <p class="cap-legend muted">
                <span><i class="sw occ" /> {{ total - freePallets }} cargados</span>
                <span><i class="sw this" /> {{ pallets }} esta carga</span>
                <span
                  ><i class="sw free" /> {{ Math.max(0, freePallets - pallets) }} libres
                  después</span
                >
              </p>
            </div>
          </section>

          <section class="card summary">
            <h2><AppIcon name="package" /> Mercancía</h2>
            <p class="muted small">Carga general paletizada</p>
            <dl class="kv small">
              <dt>Carga</dt>
              <dd>{{ shipment.pickupAddress }}</dd>
              <dt>Entrega</dt>
              <dd>{{ shipment.dropoffAddress }}</dd>
              <dt>Bultos</dt>
              <dd>
                {{ shipment.totalPositions }} palés · {{ formatKg(shipment.totalWeightKg) }} ·
                {{ formatM3(Number(shipment.totalVolumeM3)) }}
              </dd>
              <dt>Recogida</dt>
              <dd>
                {{ formatDateTime(shipment.pickupFrom) }} - {{ formatDateTime(shipment.pickupTo) }}
              </dd>
              <dt>Entrega</dt>
              <dd>
                {{ formatDateTime(shipment.dropoffFrom) }} -
                {{ formatDateTime(shipment.dropoffTo) }}
              </dd>
              <dt>Impacto en ruta</dt>
              <dd class="link-color">+{{ formatKm(match.detourM ?? 0) }} (estimado)</dd>
            </dl>
          </section>
        </div>

        <section class="card pricing">
          <div class="pricing-head">
            <div v-if="acceptedOffer">
              <p class="small strong">
                Acuerdo cerrado <span class="badge badge-info">Aceptado</span>
              </p>
              <p>
                <span class="price">{{ formatEuros(acceptedOffer.amountCents) }}</span>
                <span class="muted small"> (IVA no incl.)</span>
              </p>
              <p class="small muted">
                Reserva creada: sigue la recogida y la entrega en la operación.
              </p>
              <RouterLink
                v-if="bookingId"
                :to="`/operaciones/${bookingId}`"
                class="btn btn-primary"
              >
                <AppIcon name="truck" :size="16" /> Ver la operación
              </RouterLink>
            </div>
            <div v-else-if="theirPending">
              <p class="small strong">
                Oferta del {{ otherParty }}
                <span class="badge badge-warning">Pendiente de tu respuesta</span>
              </p>
              <p>
                <span class="price">{{ formatEuros(theirPending.amountCents) }}</span>
                <span class="muted small">
                  · caduca {{ formatDateTime(theirPending.expiresAt) }}</span
                >
              </p>
              <p v-if="theirPending.conditions" class="small muted">
                «{{ theirPending.conditions }}»
              </p>
            </div>
            <div v-else-if="myPending">
              <p class="small strong">
                Tu oferta <span class="badge badge-info">Esperando al {{ otherParty }}</span>
              </p>
              <p>
                <span class="price">{{ formatEuros(myPending.amountCents) }}</span>
                <span class="muted small"> · caduca {{ formatDateTime(myPending.expiresAt) }}</span>
              </p>
            </div>
            <div v-else>
              <p class="small strong">
                Precio orientativo del cargador
                <span class="badge badge-info">Negociable</span>
              </p>
              <p v-if="price != null">
                <span class="price">{{ formatEuros(price) }}</span>
                <span v-if="pallets" class="muted small">
                  ({{ formatEuros(Math.round(price / pallets)) }} / palé · IVA no incl.)</span
                >
              </p>
              <p v-else class="strong">Sin precio orientativo: a negociar</p>
            </div>
          </div>

          <PriceEstimateCard
            v-if="estimate"
            :estimate="estimate"
            :can-use="!closed && !myPending"
            @use="(cents) => (counterEuros = cents / 100)"
          />

          <p v-if="actionError" class="error small" role="alert">{{ actionError }}</p>

          <p v-if="closed && !acceptedOffer" class="panel small muted">
            La coincidencia está {{ matchStatusLabel[match.status].toLowerCase() }}: ya no admite
            ofertas.
          </p>
          <div v-else-if="myPending" class="counter panel">
            <p class="small muted">
              Si el {{ otherParty }} la acepta, se cierra el acuerdo. Para cambiar el importe,
              retírala y haz otra.
            </p>
            <div class="counter-actions">
              <button type="button" class="btn btn-link danger" :disabled="busy" @click="withdraw">
                Retirar mi oferta
              </button>
            </div>
          </div>
          <form v-else-if="!closed" class="counter panel" @submit.prevent="sendOffer">
            <h3>{{ theirPending ? 'Proponer contraoferta' : 'Hacer una oferta' }}</h3>
            <div class="counter-grid">
              <label class="field"
                >Importe neto propuesto (€)
                <input v-model.number="counterEuros" type="number" min="1" step="1" required />
              </label>
              <label class="field"
                >Condiciones (opcional)
                <input
                  v-model="note"
                  maxlength="2000"
                  placeholder="Ej.: tiempo extra de amarre o carga urgente"
                />
              </label>
            </div>
            <p v-if="suggestions.length" class="small suggestions">
              Sugeridos:
              <button
                v-for="s in suggestions"
                :key="s"
                type="button"
                class="tag"
                @click="counterEuros = s"
              >
                {{ formatEuros(s * 100) }}
              </button>
            </p>
            <p v-if="confirming && theirPending" class="small" role="status">
              Al aceptar se cierra el acuerdo por {{ formatEuros(theirPending.amountCents) }} con el
              {{ otherParty }}. ¿Lo confirmas?
              <button type="button" class="btn-link" @click="confirming = false">Cancelar</button>
            </p>
            <div class="counter-actions">
              <button
                v-if="theirPending"
                type="button"
                class="btn btn-link danger"
                :disabled="busy"
                @click="reject"
              >
                Rechazar
              </button>
              <template v-if="theirPending">
                <button type="submit" class="btn" :disabled="busy">
                  <AppIcon name="send" :size="16" /> Contraofertar
                </button>
                <button type="button" class="btn btn-primary" :disabled="busy" @click="accept">
                  <AppIcon name="check-circle" :size="16" />
                  {{
                    confirming
                      ? `Confirmar (${formatEuros(theirPending.amountCents)})`
                      : `Aceptar (${formatEuros(theirPending.amountCents)})`
                  }}
                </button>
              </template>
              <button v-else type="submit" class="btn btn-primary" :disabled="busy">
                <AppIcon name="send" :size="16" /> Enviar oferta
              </button>
            </div>
          </form>

          <section v-if="history.length" class="history">
            <h3 class="small strong">Historial de la negociación</h3>
            <ol>
              <li v-for="o in history" :key="o.id" class="small">
                <span class="strong">{{
                  o.madeByMe ? 'Tú' : side === 'carrier' ? 'Cargador' : 'Transportista'
                }}</span>
                <span>{{ formatEuros(o.amountCents) }}</span>
                <span class="badge" :class="o.status === 'pending' ? 'badge-warning' : ''">{{
                  offerStatusLabel[o.status]
                }}</span>
                <span class="muted">{{ formatDateTime(o.createdAt) }}</span>
                <span v-if="o.conditions" class="muted conditions">«{{ o.conditions }}»</span>
              </li>
            </ol>
          </section>
        </section>
      </div>

      <aside class="chat card">
        <header class="chat-head">
          <span class="avatar" aria-hidden="true"><AppIcon name="user" /></span>
          <div>
            <p class="strong">{{ side === 'carrier' ? 'Cargador · Tráfico' : 'Transportista' }}</p>
            <p class="small light">Contacto visible tras la reserva</p>
          </div>
        </header>
        <ol class="messages">
          <li class="small muted">
            La mensajería con la otra parte se abrirá cuando haya reserva. Mientras, negocia el
            precio con la contraoferta.
          </li>
        </ol>
        <form class="composer" @submit.prevent>
          <label class="visually-hidden" for="chat-input">Mensaje</label>
          <input id="chat-input" placeholder="Disponible tras la reserva" disabled />
          <button type="submit" class="btn btn-dark" aria-label="Enviar mensaje" disabled>
            <AppIcon name="send" :size="16" />
          </button>
        </form>
      </aside>
    </div>
  </template>
</template>

<style scoped>
.head {
  display: flex;
  flex-wrap: wrap;
  justify-content: space-between;
  gap: 16px;
  margin-bottom: 16px;
}
.head h1 {
  font-size: 24px;
}
.badges {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
  margin: 8px 0;
}
.head-actions {
  display: flex;
  gap: 8px;
  align-items: flex-start;
}
.layout {
  display: grid;
  grid-template-columns: minmax(0, 1fr) 360px;
  gap: 16px;
  align-items: start;
}
.two-cols {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(260px, 1fr));
  gap: 16px;
}
.summary {
  display: grid;
  gap: 10px;
  align-content: start;
}
.summary h2 {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 17px;
}
.kv {
  display: grid;
  grid-template-columns: auto 1fr;
  gap: 8px 12px;
  margin: 0;
}
.kv dt {
  color: var(--color-text-muted);
}
.kv dd {
  margin: 0;
  text-align: right;
  font-weight: 600;
}
.link-color {
  color: var(--color-primary-light);
}
.cap-head {
  display: flex;
  justify-content: space-between;
  margin-bottom: 6px;
}
.cap-bar {
  display: flex;
  height: 10px;
  border-radius: 4px;
  overflow: hidden;
}
.occ {
  background: var(--color-occupied);
}
.this {
  background: var(--color-primary);
}
.free {
  background: var(--color-free);
}
.cap-legend {
  display: flex;
  flex-wrap: wrap;
  gap: 4px 12px;
  margin-top: 6px;
}
.cap-legend span {
  display: inline-flex;
  align-items: center;
  gap: 4px;
}
.sw {
  display: inline-block;
  width: 10px;
  height: 10px;
  border-radius: 2px;
}
.pricing {
  display: grid;
  gap: 16px;
}
.pricing-head p.small {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 6px;
  margin-bottom: 4px;
}
.breakdown {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(150px, 1fr));
  gap: 8px;
}
.bd-row {
  display: flex;
  justify-content: space-between;
  gap: 8px;
}
.counter {
  display: grid;
  gap: 12px;
  padding: 16px;
}
.counter-grid {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(200px, 1fr));
  gap: 12px;
}
.suggestions {
  display: flex;
  align-items: center;
  gap: 6px;
}
.suggestions .tag,
.quick .tag {
  border: 1px solid var(--color-border);
  background: var(--color-surface);
  font: inherit;
  font-size: 12px;
  cursor: pointer;
}
.counter-actions {
  display: flex;
  flex-wrap: wrap;
  justify-content: flex-end;
  gap: 8px;
}
.history ol {
  display: grid;
  gap: 6px;
  list-style: none;
  margin: 8px 0 0;
  padding: 0;
}
.history li {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 4px 10px;
  padding: 6px 0;
  border-top: 1px solid var(--color-border);
}
.history .conditions {
  flex-basis: 100%;
}
.counter-actions .danger {
  color: var(--color-error);
  margin-right: auto;
}
.chat {
  display: grid;
  grid-template-rows: auto 1fr auto auto;
  padding: 0;
  overflow: hidden;
  position: sticky;
  top: 88px;
  max-height: calc(100vh - 120px);
}
.chat-head {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 14px 16px;
  background: var(--color-primary);
  color: #fff;
}
.light {
  color: #a9c6d8;
}
.avatar {
  display: inline-grid;
  place-items: center;
  width: 36px;
  height: 36px;
  border-radius: 50%;
  background: var(--color-primary-light);
}
.messages {
  display: grid;
  align-content: start;
  gap: 12px;
  list-style: none;
  margin: 0;
  padding: 16px;
  overflow-y: auto;
}
.messages li {
  display: grid;
  gap: 4px;
  max-width: 85%;
}
.messages li.mine {
  justify-self: end;
  text-align: right;
}
.bubble {
  padding: 10px 12px;
  border-radius: var(--radius);
  background: var(--color-surface-alt);
  text-align: left;
}
.mine .bubble {
  background: var(--color-primary-light);
  color: #fff;
}
.quick {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
  padding: 0 16px 8px;
}
.composer {
  display: flex;
  gap: 8px;
  padding: 12px 16px;
  border-top: 1px solid var(--color-border);
}
.composer input {
  flex: 1;
  min-width: 0;
  font: inherit;
  padding: 8px 12px;
  border: 1px solid var(--color-border-strong);
  border-radius: var(--radius);
}

@media (max-width: 960px) {
  .layout {
    grid-template-columns: 1fr;
  }
  .chat {
    position: static;
    max-height: none;
  }
}
</style>
