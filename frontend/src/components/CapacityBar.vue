<script setup lang="ts">
import { computed } from 'vue'

/** Barra de capacidad de un tramo: verde = libre, gris = ocupado. */
const props = defineProps<{ label: string; free: number; total: number }>()

const freePct = computed(() =>
  props.total > 0 ? Math.max(0, Math.min(100, (props.free / props.total) * 100)) : 0,
)
</script>

<template>
  <div class="capacity">
    <div class="capacity-head">
      <span>{{ label }}</span>
      <strong>{{ free }} / {{ total }} libres</strong>
    </div>
    <div
      class="capacity-bar"
      role="meter"
      :aria-valuenow="free"
      aria-valuemin="0"
      :aria-valuemax="total"
      :aria-label="`${label}: ${free} de ${total} posiciones libres`"
    >
      <div class="capacity-free" :style="{ width: `${freePct}%` }" />
    </div>
  </div>
</template>

<style scoped>
.capacity-head {
  display: flex;
  justify-content: space-between;
  font-size: 0.9rem;
  margin-bottom: 4px;
}
.capacity-bar {
  height: 10px;
  border-radius: 5px;
  background: var(--color-occupied);
  overflow: hidden;
}
.capacity-free {
  height: 100%;
  background: var(--color-free);
}
</style>
