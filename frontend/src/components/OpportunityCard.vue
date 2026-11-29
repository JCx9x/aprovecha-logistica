<script setup lang="ts">
import { RouterLink } from 'vue-router'
import AppIcon from '@/components/AppIcon.vue'
import { matchStatusLabel } from '@/api/matches'
import type { Opportunity } from '@/utils/opportunity'
import { formatEuros, formatKg, formatKm, formatM3 } from '@/utils/format'

/** Tarjeta de una coincidencia: mercancía compatible con la ruta (o viaje compatible con la carga). */
defineProps<{ opportunity: Opportunity; compact?: boolean; side?: 'carrier' | 'shipper' }>()
</script>

<template>
  <article class="opportunity card" :class="{ compact }">
    <div class="top">
      <div>
        <p class="leg small">
          <AppIcon name="route" :size="14" />
          {{ side === 'shipper' ? 'Viaje' : 'Tramo coincidente' }}: {{ opportunity.legLabel }}
          <span v-if="!compact" class="muted">· {{ matchStatusLabel[opportunity.status] }}</span>
        </p>
        <h3 class="route">
          {{ opportunity.origin }} <AppIcon name="arrow-right" :size="16" />
          {{ opportunity.destination }}
        </h3>
        <p class="small" :class="opportunity.urgent ? 'urgent' : 'muted'">
          <AppIcon :name="opportunity.urgent ? 'clock' : 'calendar'" :size="14" />
          {{ opportunity.window }}
        </p>
      </div>
      <div class="pricing">
        <p v-if="!compact" class="eyebrow">Precio orientativo</p>
        <p v-if="opportunity.priceCents != null">
          <span class="price">{{ formatEuros(opportunity.priceCents) }}</span>
          <span class="muted small"> neto est.</span>
        </p>
        <p v-else class="price-none strong">A negociar</p>
        <p v-if="opportunity.pricePerPalletCents != null" class="small strong per-pallet">
          {{ formatEuros(opportunity.pricePerPalletCents) }} / palé
        </p>
      </div>
    </div>
    <div class="facts panel small">
      <span>
        <AppIcon name="pallet" :size="16" />
        <strong>{{ opportunity.pallets }} palés</strong>
        <span class="muted">
          ({{ formatKg(opportunity.weightKg) }} · {{ formatM3(opportunity.volumeM3) }})</span
        >
      </span>
      <span>
        <AppIcon name="detour" :size="16" />
        <strong>+{{ formatKm(opportunity.detourM) }}</strong>
        <span class="muted"> desvío estimado</span>
      </span>
    </div>
    <div class="bottom">
      <div class="tags">
        <span class="badge badge-info">Coincidencia {{ Math.round(opportunity.score) }} %</span>
      </div>
      <div class="actions">
        <RouterLink :to="opportunity.link" class="btn btn-secondary">
          <AppIcon name="check-circle" :size="16" /> Ver coincidencia
        </RouterLink>
      </div>
    </div>
  </article>
</template>

<style scoped>
.opportunity {
  display: grid;
  gap: 12px;
  padding: 20px;
}
.opportunity:hover {
  border-color: var(--color-primary-light);
}
.top {
  display: flex;
  justify-content: space-between;
  gap: 16px;
}
.leg {
  display: flex;
  align-items: center;
  gap: 4px;
  color: var(--color-primary-light);
  font-weight: 600;
  margin-bottom: 4px;
}
.route {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 6px;
  font-size: 18px;
  margin-bottom: 4px;
}
.urgent {
  color: #b45309;
  font-weight: 600;
}
.pricing {
  text-align: right;
  flex-shrink: 0;
}
.price-none {
  margin: 0;
  color: var(--color-primary);
}
.per-pallet {
  color: var(--color-primary-light);
}
.facts {
  display: flex;
  flex-wrap: wrap;
  gap: 8px 24px;
}
.facts > span {
  display: inline-flex;
  align-items: center;
  gap: 6px;
}
.bottom {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}
.tags {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
}
.actions {
  display: flex;
  gap: 8px;
  margin-left: auto;
}

/* En columnas estrechas (mapa) el precio va debajo de la ruta. */
.compact .top {
  flex-direction: column;
  gap: 4px;
}
.compact .pricing {
  text-align: left;
}
.compact .route {
  font-size: 16px;
}

@media (max-width: 560px) {
  .top {
    flex-direction: column;
  }
  .pricing {
    text-align: left;
  }
}
</style>
