<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import AppIcon from '@web/components/AppIcon.vue'
import OfficialSeal from '@web/components/OfficialSeal.vue'
import { useTrip } from '@web/composables/useTrip'
import { tripStatusLabel } from '@web/api/trips'
import {
  getBooking,
  listMyTrackingSessions,
  sendTrackingPings,
  startBookingTracking,
  stopBookingTracking,
  type Booking,
  type TrackingSession,
} from '@web/api/bookings'
import { useSessionStore } from '@web/stores/session'
import { formatTime, nextStop } from '@web/utils/trip'
import { stopActivity } from '@/stop-activity'
import { PingUploader } from '@/ping-uploader'
import SignaturePad from '@/components/SignaturePad.vue'
import { lastKnownTrip, rememberTrip, withQueuedProofs } from '@/offline/offline-trip'
import { newProofId, proofOutbox, queuedProofs, startProofSync } from '@/offline/proof-sync'

import { photoBlob, takeDeliveryNotePhoto } from '@/native/camera'
import type { LocationPing } from '@/native/location-ping'
import {
  currentPosition,
  openLocationSettings,
  startTracking,
  TrackingPermissionError,
} from '@/native/tracking'

const session = useSessionStore()
const { trip: loadedTrip, loading, error, reload } = useTrip()

// --- Sin cobertura (E11-3): si no se puede cargar el viaje se enseña el último conocido, y las
// paradas con una prueba guardada en el móvil se dan por hechas hasta que se envíe.
const offline = computed(() => !loadedTrip.value && !!(error.value || session.error))
const lastTrip = computed(() =>
  offline.value && session.orgId ? lastKnownTrip(session.orgId) : null,
)
watch(loading, (now) => {
  if (!now && session.orgId && !error.value && !session.error)
    rememberTrip(session.orgId, loadedTrip.value)
})
const trip = computed(() => {
  const t = loadedTrip.value ?? lastTrip.value
  return t ? withQueuedProofs(t, queuedProofs.value) : null
})
const pendingProofs = computed(() => queuedProofs.value.filter((p) => p.state === 'pending'))
const rejectedProofs = computed(() => queuedProofs.value.filter((p) => p.state === 'rejected'))
// Al enviarse lo pendiente, el viaje y la reserva del servidor ya lo reflejan
watch(
  () => pendingProofs.value.length,
  async (now, before) => {
    if (now < before) {
      await reload()
      await refreshSessions()
    }
  },
)

const next = computed(() => (trip.value ? nextStop(trip.value) : undefined))
const steps = computed(() => {
  const t = trip.value
  if (!t) return []
  return t.stops.map((s) => ({
    id: s.id,
    label: s.address,
    detail: s.arrivedAt
      ? `Llegada ${formatTime(s.arrivedAt)} h`
      : s.windowStart
        ? `Ventana desde ${formatTime(s.windowStart)} h`
        : stopActivity(t, s),
    state:
      s.arrivedAt || (s.kind === 'origin' && t.status === 'in_progress')
        ? 'done'
        : s.id === next.value?.id
          ? 'current'
          : 'pending',
  }))
})

// --- Operación de la siguiente parada: recogida o entrega de una reserva (E11-3)
const operation = computed(() => {
  const t = trip.value
  const stop = next.value
  if (!t || !stop) return null
  const load = t.loads.find(
    (l) => l.bookingId && (l.pickupStopId === stop.id || l.dropoffStopId === stop.id),
  )
  if (!load?.bookingId) return null
  return {
    bookingId: load.bookingId,
    stage: (load.pickupStopId === stop.id ? 'pickup' : 'dropoff') as 'pickup' | 'dropoff',
  }
})
const booking = ref<Booking | null>(null)

async function loadBooking() {
  const orgId = session.orgId
  booking.value =
    orgId && operation.value
      ? await getBooking(orgId, operation.value.bookingId).catch(() => null)
      : null
}
watch(() => operation.value?.bookingId, loadBooking, { immediate: true })

const photos = ref<string[]>([])
const photoError = ref<string | null>(null)
const remarks = ref('')
const receiverName = ref('')
const trackingConsent = ref(false)
const signaturePad = ref<InstanceType<typeof SignaturePad> | null>(null)
const submitting = ref(false)
const submitError = ref<string | null>(null)
const notice = ref<string | null>(null)

async function addPhoto() {
  photoError.value = null
  try {
    photos.value.push(await takeDeliveryNotePhoto())
  } catch (error) {
    photoError.value = error instanceof Error ? error.message : 'No se pudo hacer la foto.'
  }
}

function resetForm() {
  photos.value = []
  remarks.value = ''
  receiverName.value = ''
  trackingConsent.value = false
  signaturePad.value?.clear()
}

/** Lo mismo que exige la API, para no guardar sin cobertura una prueba que luego rechazará. */
function missing(stage: 'pickup' | 'dropoff', signature: Blob | null): string | null {
  if (stage === 'pickup')
    return photos.value.length ? null : 'Haz al menos una foto del albarán o de la carga.'
  if (!receiverName.value.trim()) return 'Escribe el nombre de quien recibe.'
  return signature ? null : 'Falta la firma del receptor.'
}

/**
 * La prueba se guarda en el móvil y se envía en el acto; sin cobertura se queda guardada y se
 * envía sola al recuperarla (ver offline/proof-outbox.ts).
 */
async function confirmOperation() {
  const op = operation.value
  const orgId = session.orgId
  const t = trip.value
  const stop = next.value
  if (!op || !orgId || !t || !stop) return
  submitting.value = true
  submitError.value = null
  notice.value = null
  try {
    const signature = op.stage === 'dropoff' ? ((await signaturePad.value?.toBlob()) ?? null) : null
    const problem = missing(op.stage, signature)
    if (problem) {
      submitError.value = problem
      return
    }
    const result = await proofOutbox.add({
      id: newProofId(),
      orgId,
      bookingId: op.bookingId,
      tripId: t.id,
      stopId: stop.id,
      stage: op.stage,
      recordedAt: new Date().toISOString(),
      photos: await Promise.all(photos.value.map(photoBlob)),
      signature,
      receiverName: receiverName.value.trim(),
      remarks: remarks.value.trim(),
      location: await currentPosition(),
      trackingConsent: op.stage === 'pickup' && trackingConsent.value,
    })
    if (result.kind === 'rejected') {
      submitError.value = result.message
      return
    }
    const what = op.stage === 'pickup' ? 'La recogida' : 'La entrega'
    notice.value =
      result.kind === 'queued'
        ? `Sin cobertura. ${what} queda guardada en el móvil y se enviará sola al recuperar la conexión.`
        : op.stage === 'pickup'
          ? 'Recogida registrada. El cargador ya puede ver las fotos.'
          : 'Entrega registrada con la firma del receptor.'
    resetForm()
    if (result.kind === 'sent') {
      await reload()
      await refreshSessions()
    }
  } catch (error) {
    submitError.value = error instanceof Error ? error.message : 'No se pudo registrar.'
  } finally {
    submitting.value = false
  }
}

// --- Seguimiento GPS (E11-1, E11-2). Solo se envía con una sesión activa, que abre el
// consentimiento del conductor y cierra la entrega.
const sessions = ref<TrackingSession[]>([])
const tracking = computed(() => sessions.value.length > 0)
const lastPing = ref<LocationPing | null>(null)
const trackingError = ref<string | null>(null)
const permissionDenied = ref(false)
let stopWatcher: (() => Promise<void>) | null = null
let flushTimer: ReturnType<typeof setInterval> | undefined

const uploader = new PingUploader(
  (pings) => sendTrackingPings(session.orgId!, pings),
  () => void refreshSessions(),
)

/** Reserva con la mercancía a bordo para la que se puede activar el seguimiento. */
const onBoard = computed(() =>
  booking.value && ['picked_up', 'in_transit'].includes(booking.value.status)
    ? booking.value
    : null,
)

async function refreshSessions() {
  const orgId = session.orgId
  sessions.value = orgId ? await listMyTrackingSessions(orgId).catch(() => sessions.value) : []
  await syncWatcher()
}

/** Arranca o para el GPS del móvil según haya o no sesiones activas. */
async function syncWatcher() {
  if (tracking.value && !stopWatcher) {
    try {
      stopWatcher = await startTracking(
        (ping) => {
          lastPing.value = ping
          void uploader.add(ping)
        },
        (error) => {
          permissionDenied.value = error instanceof TrackingPermissionError
          trackingError.value = error.message
        },
      )
      flushTimer = setInterval(() => void uploader.flush(), 30_000)
    } catch (error) {
      trackingError.value = error instanceof Error ? error.message : 'No se pudo iniciar.'
    }
  } else if (!tracking.value && stopWatcher) {
    await uploader.flush()
    await stopWatcher()
    stopWatcher = null
    clearInterval(flushTimer)
  }
}

async function toggleTracking() {
  const orgId = session.orgId
  if (!orgId) return
  trackingError.value = null
  try {
    if (tracking.value) {
      await uploader.flush()
      await Promise.all(sessions.value.map((s) => stopBookingTracking(orgId, s.bookingId)))
    } else if (onBoard.value) {
      await startBookingTracking(orgId, onBoard.value.id)
    }
    await refreshSessions()
  } catch (error) {
    trackingError.value =
      error instanceof Error ? error.message : 'No se pudo cambiar el seguimiento.'
  }
}

function discardProof(id: string) {
  void proofOutbox.discard(id)
}

const proofTime = (iso: string) => formatTime(iso)

onMounted(async () => {
  void startProofSync()
  await session.ensureLoaded()
  await refreshSessions()
})
onBeforeUnmount(() => {
  clearInterval(flushTimer)
  void uploader.flush()
  void stopWatcher?.()
})

// TODO(E11-4): apertura de incidencias contra la API.
function notAvailable(what: string) {
  notice.value = `${what}: disponible cuando la API de incidencias esté lista.`
}
</script>

<template>
  <section class="card head">
    <div class="head-top">
      <span class="badge badge-info badge-dot">{{
        trip ? tripStatusLabel[trip.status] : 'Sin viaje'
      }}</span>
      <button
        type="button"
        class="btn btn-danger-soft small-btn"
        @click="notAvailable('Incidencias')"
      >
        <AppIcon name="alert" :size="16" /> Abrir incidencia
      </button>
    </div>
    <h1>{{ next ? next.address : 'Sin paradas pendientes' }}</h1>
    <p v-if="trip && next" class="muted small">{{ stopActivity(trip, next) }}</p>
    <p v-else-if="loading" class="muted small">Cargando…</p>
    <p v-else-if="error" class="error small" role="alert">{{ error }}</p>
    <p v-if="offline && trip" class="small offline" role="status">
      Sin conexión: estás viendo el último viaje cargado.
    </p>
    <p v-else class="muted small">No hay ningún viaje en ruta o publicado.</p>
  </section>

  <section v-if="steps.length" class="card">
    <h2>Progreso del viaje</h2>
    <ol class="steps">
      <li v-for="(s, i) in steps" :key="s.id" :class="s.state">
        <span class="dot">
          <AppIcon v-if="s.state === 'done'" name="check" :size="14" />
          <AppIcon v-else-if="s.state === 'current'" name="truck" :size="14" />
        </span>
        <span class="step-text">
          <strong>{{ i + 1 }}. {{ s.label }}</strong>
          <span class="small muted">{{ s.detail }}</span>
        </span>
      </li>
    </ol>
  </section>

  <section class="card stack-sm">
    <h2>Seguimiento GPS</h2>
    <p v-if="!tracking" class="muted">
      Solo se comparte tu ubicación con el cargador desde la recogida hasta la entrega, y solo si lo
      aceptas.
    </p>
    <p v-else class="status-active" role="status">
      <span class="live" aria-hidden="true" /> Seguimiento activo
      <span v-if="lastPing" class="small">
        · {{ lastPing.latitude.toFixed(4) }}, {{ lastPing.longitude.toFixed(4) }}
        <template v-if="lastPing.speedKmh != null"> · {{ lastPing.speedKmh }} km/h</template>
      </span>
    </p>
    <button
      v-if="tracking || onBoard"
      class="btn btn-secondary btn-block"
      type="button"
      @click="toggleTracking"
    >
      <AppIcon name="navigation" />
      {{ tracking ? 'Detener seguimiento' : 'Compartir mi ubicación hasta la entrega' }}
    </button>
    <p v-if="trackingError" class="error" role="alert">
      {{ trackingError }}
      <button v-if="permissionDenied" class="link" type="button" @click="openLocationSettings">
        Abrir ajustes
      </button>
    </p>
  </section>

  <section v-if="operation" class="card stack-sm proof">
    <div class="row">
      <h2>{{ operation.stage === 'pickup' ? 'Prueba de recogida' : 'Prueba de entrega' }}</h2>
      <span class="badge">e-CMR</span>
    </div>
    <div class="seal-row">
      <OfficialSeal :size="72" />
      <p class="small muted">
        {{
          operation.stage === 'pickup'
            ? 'Haz al menos una foto del albarán o de la carga antes de salir.'
            : 'Cuando el receptor firme, el e-CMR quedará sellado por JunCan.'
        }}
      </p>
    </div>
    <p class="small strong">Fotos de la carga y del albarán</p>
    <div class="photos">
      <img v-for="src in photos" :key="src" :src="src" alt="Foto del albarán" />
      <button type="button" class="photo-add" @click="addPhoto">
        <AppIcon name="camera" :size="24" />
        <span class="small">Hacer foto</span>
      </button>
    </div>
    <p v-if="photoError" class="error" role="alert">{{ photoError }}</p>
    <template v-if="operation.stage === 'dropoff'">
      <label class="field">
        Nombre de quien recibe
        <input v-model="receiverName" type="text" autocomplete="name" />
      </label>
      <div class="field">
        Firma del receptor
        <SignaturePad ref="signaturePad" />
      </div>
    </template>
    <label class="field">
      Observaciones (opcional)
      <textarea v-model="remarks" rows="2" placeholder="Palés dañados, faltas, retrasos…" />
    </label>
    <label v-if="operation.stage === 'pickup'" class="consent">
      <input v-model="trackingConsent" type="checkbox" />
      <span class="small">
        Compartir mi ubicación con el cargador hasta la entrega. Se detiene sola al entregar.
      </span>
    </label>
    <button
      type="button"
      class="btn btn-primary btn-block"
      :disabled="submitting"
      @click="confirmOperation"
    >
      <AppIcon name="check" />
      {{
        submitting
          ? 'Enviando…'
          : operation.stage === 'pickup'
            ? 'Confirmar recogida'
            : 'Confirmar entrega'
      }}
    </button>
    <p v-if="submitError" class="error" role="alert">{{ submitError }}</p>
  </section>
  <p v-if="notice" class="small notice" role="status">{{ notice }}</p>

  <section v-if="queuedProofs.length" class="card stack-sm outbox">
    <h2>Pendiente de enviar</h2>
    <p v-if="pendingProofs.length" class="small muted">
      Se guardan en el móvil y se envían solas cuando vuelva la cobertura. No cierres la sesión.
    </p>
    <ul>
      <li v-for="p in pendingProofs" :key="p.id">
        <AppIcon name="clock" :size="16" />
        <span class="small">
          {{ p.stage === 'pickup' ? 'Recogida' : 'Entrega' }} registrada a las
          {{ proofTime(p.recordedAt) }} h
        </span>
      </li>
      <li v-for="p in rejectedProofs" :key="p.id" class="rejected">
        <AppIcon name="alert" :size="16" />
        <span class="small">
          {{ p.stage === 'pickup' ? 'Recogida' : 'Entrega' }} de las {{ proofTime(p.recordedAt) }} h
          no aceptada: {{ p.error }}
        </span>
        <button type="button" class="link small" @click="discardProof(p.id)">Descartar</button>
      </li>
    </ul>
  </section>

  <!-- TODO: enlace tel: cuando exista el teléfono de asistencia. -->
  <div class="help card">
    <AppIcon name="phone" :size="22" />
    <span>
      <strong>Asistencia 24 h en ruta</strong>
      <span class="small light">Teléfono de tráfico pendiente de definir</span>
    </span>
  </div>
</template>

<style scoped>
h1 {
  font-size: 20px;
}
h2 {
  font-size: 16px;
}
.head {
  display: grid;
  gap: 8px;
}
.head-top,
.row {
  display: flex;
  flex-wrap: wrap;
  justify-content: space-between;
  align-items: center;
  gap: 8px;
}
.small-btn {
  min-height: 36px;
  padding: 4px 12px;
  font-size: 13px;
}
.stack-sm {
  display: grid;
  gap: 12px;
}
.steps {
  display: grid;
  gap: 0;
  list-style: none;
  margin: 12px 0 0;
  padding: 0;
}
.steps li {
  position: relative;
  display: flex;
  gap: 12px;
  padding-bottom: 14px;
}
.steps li:not(:last-child)::before {
  content: '';
  position: absolute;
  left: 11px;
  top: 24px;
  bottom: 0;
  width: 2px;
  background: var(--color-border);
}
.dot {
  display: inline-grid;
  place-items: center;
  flex-shrink: 0;
  width: 24px;
  height: 24px;
  border-radius: 50%;
  border: 2px solid var(--color-border-strong);
  background: var(--color-surface);
  color: #fff;
}
.done .dot {
  background: var(--color-primary-light);
  border-color: var(--color-primary-light);
}
.current .dot {
  background: var(--color-primary);
  border-color: var(--color-primary);
}
.current .step-text {
  flex: 1;
  padding: 8px 10px;
  margin-top: -8px;
  border-radius: var(--radius);
  background: var(--color-primary-soft);
}
.step-text {
  display: grid;
  color: var(--color-primary);
}
.status-active {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 6px;
  font-weight: 600;
  color: var(--color-primary);
}
.live {
  width: 10px;
  height: 10px;
  border-radius: 50%;
  background: var(--color-primary-light);
}
.error {
  color: var(--color-error);
}
.link {
  background: none;
  border: none;
  padding: 0;
  font: inherit;
  color: var(--color-primary-light);
  text-decoration: underline;
}
.seal-row {
  display: flex;
  align-items: center;
  gap: 12px;
}
.photos {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 8px;
}
.photos img,
.photo-add {
  width: 100%;
  aspect-ratio: 1;
  border-radius: var(--radius);
}
.photos img {
  object-fit: cover;
}
.photo-add {
  display: grid;
  place-content: center;
  justify-items: center;
  gap: 4px;
  border: 1px dashed var(--color-border-strong);
  background: var(--color-surface-alt);
  color: var(--color-primary-light);
  font: inherit;
  cursor: pointer;
}
.consent {
  display: flex;
  gap: 10px;
  align-items: flex-start;
}
.consent input {
  width: 20px;
  height: 20px;
  margin-top: 2px;
}
.offline {
  padding: 8px 10px;
  border-radius: var(--radius);
  background: var(--color-surface-alt);
}
.outbox ul {
  display: grid;
  gap: 8px;
  list-style: none;
  margin: 0;
  padding: 0;
}
.outbox li {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
  color: var(--color-primary);
}
.outbox li.rejected {
  color: var(--color-error);
}
.notice {
  padding: 10px 12px;
  border-radius: var(--radius);
  background: var(--color-primary-soft);
  color: var(--color-primary);
}
.help {
  display: flex;
  align-items: center;
  gap: 12px;
  background: var(--color-primary);
  border-color: var(--color-primary);
  color: #fff;
  text-decoration: none;
}
.help > span {
  display: grid;
}
.light {
  color: #a9c6d8;
}
</style>
