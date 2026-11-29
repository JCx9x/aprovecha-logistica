<script setup lang="ts">
import { onBeforeUnmount, ref } from 'vue'
import CapacityBar from '@web/components/CapacityBar.vue'

import { takeDeliveryNotePhoto } from '@/native/camera'
import type { LocationPing } from '@/native/location-ping'
import { registerPush, type PushStatus } from '@/native/push'
import { openLocationSettings, startTracking, TrackingPermissionError } from '@/native/tracking'

// Datos de ejemplo hasta que exista el módulo de viajes (historia E1-5).
const nextStop = { kind: 'Entrega', place: 'Córdoba · Polígono Las Quemadas', time: '11:30' }
const demoLegs = [
  { label: 'Albacete → Córdoba', free: 12, total: 33 },
  { label: 'Córdoba → Sevilla', free: 8, total: 33 },
]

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
  <section class="card">
    <p class="muted">Siguiente parada · {{ nextStop.time }}</p>
    <h1>{{ nextStop.kind }}: {{ nextStop.place }}</h1>
    <div class="legs">
      <CapacityBar v-for="leg in demoLegs" :key="leg.label" v-bind="leg" />
    </div>
  </section>

  <section class="card">
    <h2>Seguimiento</h2>
    <p v-if="!tracking" class="muted">
      Solo se comparte tu ubicación durante esta operación, desde la recogida hasta la entrega.
    </p>
    <p v-else class="status-active" role="status">
      Seguimiento activo
      <span v-if="lastPing">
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
      {{ tracking ? 'Detener seguimiento' : 'Iniciar seguimiento' }}
    </button>
    <p v-if="trackingError" class="error" role="alert">
      {{ trackingError }}
      <button v-if="permissionDenied" class="link" type="button" @click="openLocationSettings">
        Abrir ajustes
      </button>
    </p>
  </section>

  <section class="card">
    <h2>Albarán</h2>
    <div v-if="photos.length" class="photos">
      <img v-for="src in photos" :key="src" :src="src" alt="Foto del albarán" />
    </div>
    <button class="btn btn-block" type="button" @click="addPhoto">Hacer foto del albarán</button>
    <p v-if="photoError" class="error" role="alert">{{ photoError }}</p>
  </section>

  <section class="card">
    <h2>Avisos</h2>
    <p v-if="pushStatus" class="muted" role="status">{{ pushMessages[pushStatus] }}</p>
    <button v-else class="btn btn-block" type="button" @click="enablePush">Activar avisos</button>
  </section>
</template>

<style scoped>
h1 {
  font-size: 1.3rem;
  margin: 4px 0 16px;
}
h2 {
  font-size: 1.1rem;
  margin-top: 0;
}
.legs {
  display: grid;
  gap: 12px;
}
.status-active {
  font-weight: 600;
  color: var(--color-primary);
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
.photos {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 8px;
  margin-bottom: 12px;
}
.photos img {
  width: 100%;
  aspect-ratio: 1;
  object-fit: cover;
  border-radius: var(--radius);
}
</style>
