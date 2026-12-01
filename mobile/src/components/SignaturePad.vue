<script setup lang="ts">
/**
 * Firma de quien recibe la mercancía, con el dedo sobre la pantalla (E11-3). Se entrega como PNG
 * con `toBlob()`.
 */
import { onMounted, ref } from 'vue'

const canvas = ref<HTMLCanvasElement | null>(null)
const empty = ref(true)
let drawing = false

function context(): CanvasRenderingContext2D | null {
  return canvas.value?.getContext('2d') ?? null
}

function point(event: PointerEvent) {
  const rect = canvas.value!.getBoundingClientRect()
  return {
    x: ((event.clientX - rect.left) * canvas.value!.width) / rect.width,
    y: ((event.clientY - rect.top) * canvas.value!.height) / rect.height,
  }
}

function start(event: PointerEvent) {
  const ctx = context()
  if (!ctx) return
  drawing = true
  canvas.value!.setPointerCapture?.(event.pointerId)
  const { x, y } = point(event)
  ctx.beginPath()
  ctx.moveTo(x, y)
}

function move(event: PointerEvent) {
  const ctx = context()
  if (!drawing || !ctx) return
  const { x, y } = point(event)
  ctx.lineTo(x, y)
  ctx.stroke()
  empty.value = false
}

function end() {
  drawing = false
}

function clear() {
  const ctx = context()
  if (!ctx || !canvas.value) return
  ctx.clearRect(0, 0, canvas.value.width, canvas.value.height)
  empty.value = true
}

onMounted(() => {
  const ctx = context()
  if (!ctx) return
  ctx.lineWidth = 4
  ctx.lineCap = 'round'
  ctx.lineJoin = 'round'
  ctx.strokeStyle = '#0b2a3f'
})

/** La firma en PNG, o `null` si el receptor no ha firmado. */
function toBlob(): Promise<Blob | null> {
  if (empty.value || !canvas.value) return Promise.resolve(null)
  return new Promise((resolve) => canvas.value!.toBlob((blob) => resolve(blob), 'image/png'))
}

defineExpose({ toBlob, clear, empty })
</script>

<template>
  <div class="signature">
    <canvas
      ref="canvas"
      width="600"
      height="240"
      aria-label="Espacio para la firma de quien recibe"
      @pointerdown.prevent="start"
      @pointermove.prevent="move"
      @pointerup="end"
      @pointerleave="end"
      @pointercancel="end"
    />
    <div class="signature-foot">
      <span class="small muted">{{ empty ? 'Firma aquí con el dedo' : 'Firma recogida' }}</span>
      <button type="button" class="btn-link small" :disabled="empty" @click="clear">Borrar</button>
    </div>
  </div>
</template>

<style scoped>
.signature {
  display: grid;
  gap: 6px;
}
canvas {
  width: 100%;
  aspect-ratio: 5 / 2;
  border: 1px dashed var(--color-border-strong);
  border-radius: var(--radius);
  background: #fff;
  touch-action: none;
}
.signature-foot {
  display: flex;
  justify-content: space-between;
  align-items: center;
}
</style>
