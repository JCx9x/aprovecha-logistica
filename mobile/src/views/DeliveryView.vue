<script setup lang="ts">
import { computed, onBeforeUnmount, ref } from 'vue'
import AppIcon from '@web/components/AppIcon.vue'
import OfficialSeal from '@web/components/OfficialSeal.vue'
import { useTrip } from '@web/composables/useTrip'
import { tripStatusLabel } from '@web/api/trips'
import { formatTime, nextStop } from '@web/utils/trip'
import { stopActivity } from '@/stop-activity'

import { takeDeliveryNotePhoto } from '@/native/camera'
import type { LocationPing } from '@/native/location-ping'
import { openLocationSettings, startTracking, TrackingPermissionError } from '@/native/tracking'

// Siguiente parada del viaje activo. TODO(E10): la operación (reserva) cuando exista su API.
const { trip, loading, error } = useTrip()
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

// --- Seguimiento GPS (E11-1). TODO(E11-2): enviar las posiciones a la API.
let stopTracking: (() => Promise<void>) | null = null
const tracking = ref(false)
const lastPing = ref<LocationPing | null>(null)
const trackingError = ref<string | null>(null)
const permissionDenied = ref(false)

async function toggleTracking() {
  trackingError.value = null
  if (stopTracking) {
    await stopTracking()
    stopTracking = null
    tracking.value = false
    return
  }
  try {
    stopTracking = await startTracking(
      (ping) => (lastPing.value = ping),
      (error) => {
        permissionDenied.value = error instanceof TrackingPermissionError
        trackingError.value = error.message
      },
    )
    tracking.value = true
  } catch (error) {
    trackingError.value = error instanceof Error ? error.message : 'No se pudo iniciar.'
  }
}

onBeforeUnmount(() => stopTracking?.())

// --- Fotos del albarán (E11-3). TODO: subir a S3 con URL prefirmada y guardar en delivery_proofs.
const photos = ref<string[]>([])
const photoError = ref<string | null>(null)

async function addPhoto() {
  photoError.value = null
  try {
    photos.value.push(await takeDeliveryNotePhoto())
  } catch (error) {
    photoError.value = error instanceof Error ? error.message : 'No se pudo hacer la foto.'
  }
}

// TODO(E11-4): firma del receptor con QR y apertura de incidencias contra la API.
const notice = ref<string | null>(null)
function notAvailable(what: string) {
  notice.value = `${what}: disponible cuando la API de operaciones esté lista.`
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
      Solo se comparte tu ubicación durante el viaje, desde la recogida hasta la entrega.
    </p>
    <p v-else class="status-active" role="status">
      <span class="live" aria-hidden="true" /> Seguimiento activo
      <span v-if="lastPing" class="small">
        · {{ lastPing.latitude.toFixed(4) }}, {{ lastPing.longitude.toFixed(4) }}
        <template v-if="lastPing.speedKmh != null"> · {{ lastPing.speedKmh }} km/h</template>
      </span>
    </p>
    <button
      class="btn btn-block"
      :class="tracking ? '' : 'btn-primary'"
      type="button"
      @click="toggleTracking"
    >
      <AppIcon name="navigation" />
      {{ tracking ? 'Detener seguimiento' : 'Iniciar seguimiento' }}
    </button>
    <p v-if="trackingError" class="error" role="alert">
      {{ trackingError }}
      <button v-if="permissionDenied" class="link" type="button" @click="openLocationSettings">
        Abrir ajustes
      </button>
    </p>
  </section>

  <section class="card stack-sm">
    <div class="row">
      <h2>Prueba de entrega</h2>
      <span class="badge">e-CMR</span>
    </div>
    <div class="seal-row">
      <OfficialSeal :size="72" />
      <p class="small muted">
        Cuando el receptor firme, el e-CMR quedará sellado por JunCan y se liberará el pago.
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
    <div class="panel stack-sm">
      <p class="small">
        <strong>Firma del receptor</strong> · <span class="muted">Pendiente</span>
      </p>
      <p class="small muted">{{ next?.address ?? 'Sin parada pendiente' }}</p>
      <button
        type="button"
        class="btn btn-secondary btn-block"
        @click="notAvailable('Firma con QR')"
      >
        <AppIcon name="qr" /> Mostrar QR para la firma
      </button>
    </div>
    <p v-if="notice" class="small notice" role="status">{{ notice }}</p>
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
