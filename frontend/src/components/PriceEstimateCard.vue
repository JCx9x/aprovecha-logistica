<script setup lang="ts">
/**
 * Precio recomendado de aprovechamiento (E8-1): el importe y de dónde sale (espacio, desvío,
 * peajes, carga y descarga y margen). Es orientativo: las partes negocian el precio final.
 */
import { ref } from 'vue'
import AppIcon from './AppIcon.vue'
import type { PriceEstimate } from '../api/matches'
import { formatEuros } from '../utils/format'

defineProps<{ estimate: PriceEstimate; canUse: boolean }>()
defineEmits<{ use: [cents: number] }>()

const open = ref(false)
</script>

<template>
  <div class="estimate panel">
    <div class="row">
      <div>
        <p class="eyebrow">Precio recomendado</p>
        <p>
          <span class="price">{{ formatEuros(estimate.recommendedCents) }}</span>
          <span class="muted small"> (IVA no incl.)</span>
        </p>
      </div>
      <button
        v-if="canUse"
        type="button"
        class="btn btn-secondary"
        @click="$emit('use', estimate.recommendedCents)"
      >
        Usar este precio
      </button>
    </div>
    <button type="button" class="btn btn-link explain" :aria-expanded="open" @click="open = !open">
      <AppIcon name="info" :size="16" /> {{ open ? 'Ocultar el cálculo' : 'Cómo se calcula' }}
    </button>
    <template v-if="open">
      <table class="lines">
        <tbody>
          <tr v-for="l in estimate.lines" :key="l.concept">
            <th scope="row">{{ l.concept }}</th>
            <td class="small muted">{{ l.detail }}</td>
            <td class="amount">{{ formatEuros(l.cents, true) }}</td>
          </tr>
        </tbody>
      </table>
      <p v-if="estimate.floorApplied" class="small">
        El cálculo queda por debajo del mínimo, así que se recomienda
        {{ formatEuros(estimate.floorCents) }}.
      </p>
      <p v-if="estimate.estimated" class="small muted">
        Estimación: los kilómetros salen de la distancia en línea recta y todavía no incluye peajes.
        Se afinará con las rutas de camión.
      </p>
    </template>
  </div>
</template>

<style scoped>
.estimate {
  display: grid;
  gap: 8px;
}
.row {
  display: flex;
  flex-wrap: wrap;
  justify-content: space-between;
  align-items: center;
  gap: 8px;
}
.explain {
  justify-self: start;
  padding: 0;
}
.lines {
  width: 100%;
  border-collapse: collapse;
}
.lines th,
.lines td {
  padding: 6px 4px;
  border-top: 1px solid var(--color-border);
  text-align: left;
  vertical-align: top;
}
.lines th {
  font-weight: 600;
  white-space: nowrap;
}
.amount {
  text-align: right;
  white-space: nowrap;
}
</style>
