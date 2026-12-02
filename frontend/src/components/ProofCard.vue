<script setup lang="ts">
/**
 * Prueba de recogida o entrega (E11-3): fotos, firma, quien recibe y observaciones. Las imágenes
 * van protegidas por el token, así que se descargan con la API y se muestran como `blob:`.
 */
import { computed, onBeforeUnmount, ref, watch } from 'vue'
import { getProofFile, type BookingProof } from '../api/bookings'
import { formatDateTime } from '../utils/trip'

const props = defineProps<{ orgId: string; bookingId: string; proof: BookingProof }>()

/** Se registró sin cobertura y llegó más tarde (más de 5 minutos después). */
const sentLater = computed(
  () =>
    !!props.proof.recordedAt &&
    Date.parse(props.proof.createdAt) - Date.parse(props.proof.recordedAt) > 5 * 60_000,
)

const photos = ref<string[]>([])
const signature = ref<string | null>(null)
const error = ref('')

function release() {
  photos.value.forEach((url) => URL.revokeObjectURL(url))
  if (signature.value) URL.revokeObjectURL(signature.value)
  photos.value = []
  signature.value = null
}

async function load() {
  release()
  error.value = ''
  const { orgId, bookingId, proof } = props
  try {
    const blobs = await Promise.all(
      Array.from({ length: proof.photoCount }, (_, i) =>
        getProofFile(orgId, bookingId, proof.id, i),
      ),
    )
    photos.value = blobs.map((b) => URL.createObjectURL(b))
    if (proof.hasSignature) {
      signature.value = URL.createObjectURL(
        await getProofFile(orgId, bookingId, proof.id, 'signature'),
      )
    }
  } catch {
    error.value = 'No se pudieron cargar las imágenes de la prueba.'
  }
}

watch(() => props.proof.id, load, { immediate: true })
onBeforeUnmount(release)
</script>

<template>
  <article class="proof">
    <p class="strong">
      {{ proof.stage === 'pickup' ? 'Recogida' : 'Entrega' }}
      <span class="small muted">· {{ formatDateTime(proof.recordedAt ?? proof.createdAt) }}</span>
    </p>
    <p v-if="sentLater" class="small muted">
      Registrada sin conexión; llegó a JunCan el {{ formatDateTime(proof.createdAt) }}.
    </p>
    <p v-if="proof.receiverName" class="small">
      Recibe: <strong>{{ proof.receiverName }}</strong>
    </p>
    <p v-if="proof.remarks" class="small muted">Observaciones: {{ proof.remarks }}</p>
    <div v-if="photos.length" class="photos">
      <a v-for="(src, i) in photos" :key="src" :href="src" target="_blank" rel="noopener">
        <img
          :src="src"
          :alt="`Foto ${i + 1} de la ${proof.stage === 'pickup' ? 'recogida' : 'entrega'}`"
        />
      </a>
    </div>
    <img v-if="signature" class="signature" :src="signature" alt="Firma de quien recibe" />
    <p v-if="error" class="small error" role="alert">{{ error }}</p>
  </article>
</template>

<style scoped>
.proof {
  display: grid;
  gap: 6px;
  padding-top: 12px;
  border-top: 1px solid var(--color-border);
}
.photos {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 6px;
}
.photos img {
  width: 100%;
  aspect-ratio: 1;
  object-fit: cover;
  border-radius: var(--radius);
}
.signature {
  max-width: 100%;
  max-height: 120px;
  padding: 6px;
  border: 1px solid var(--color-border);
  border-radius: var(--radius);
  background: #fff;
}
.error {
  color: var(--color-error);
}
</style>
