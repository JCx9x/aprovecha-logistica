<script setup lang="ts">
import { computed } from 'vue'

/** Barra de capacidad de un tramo: gris = ocupado, verde = libre (siempre a la derecha). */
const props = defineProps<{ label: string; free: number; total: number; unit?: string }>()

const clampedFree = computed(() => Math.max(0, Math.min(props.total, props.free)))
const occupied = computed(() => props.total - clampedFree.value)
const freePct = computed(() => (props.total > 0 ? (clampedFree.value / props.total) * 100 : 0))
</script>

<template>
  <div class="capacity">
    <div class="capacity-head">
      <span class="capacity-label">{{ label }}</span>
      <strong class="free-text">{{ clampedFree }} / {{ total }} libres</strong>
    </div>
    <div
      class="capacity-bar"
      role="meter"
      :aria-valuenow="clampedFree"
      aria-valuemin="0"
      :aria-valuemax="total"
      :aria-label="`${label}: ${clampedFree} de ${total} ${unit ?? 'posiciones'} libres`"
    >
      <div v-if="occupied > 0" class="capacity-occupied" :style="{ width: `${100 - freePct}%` }">
        <span v-if="100 - freePct >= 18">{{ occupied }} ocup.</span>
      </div>
      <div v-if="clampedFree > 0" class="capacity-free" :style="{ width: `${freePct}%` }">
        <span v-if="freePct >= 18">{{ clampedFree }} libres</span>
      </div>
    </div>
    <div class="capacity-foot muted small">
      <span>{{ occupied }} {{ unit ?? 'palés' }} en curso</span>
      <span>{{ clampedFree }} posiciones disponibles</span>
    </div>
  </div>
</template>

<style scoped>
.capacity-head {
  display: flex;
  justify-content: space-between;
  gap: 8px;
  font-size: 13px;
  margin-bottom: 4px;
}
.capacity-label {
  font-weight: 600;
  color: var(--color-primary);
}
.capacity-bar {
  display: flex;
  height: 16px;
  border-radius: 4px;
  background: var(--color-surface-alt);
  overflow: hidden;
}
.capacity-occupied,
.capacity-free {
  display: flex;
  align-items: center;
  justify-content: center;
  height: 100%;
  color: #fff;
  font-size: 10px;
  font-weight: 600;
  white-space: nowrap;
}
.capacity-occupied {
  background: var(--color-occupied);
}
.capacity-free {
  background: var(--color-free);
}
.capacity-foot {
  display: flex;
  justify-content: space-between;
  margin-top: 4px;
}
</style>
