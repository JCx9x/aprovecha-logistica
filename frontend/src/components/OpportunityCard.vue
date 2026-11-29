<script setup lang="ts">
import { RouterLink } from 'vue-router'
import AppIcon from '@/components/AppIcon.vue'
import type { Opportunity } from '@/demo/data'
import { formatEuros, formatKg, formatKm, formatM3 } from '@/utils/format'

/** Tarjeta de una mercancía compatible con la ruta del transportista. */
defineProps<{ opportunity: Opportunity; compact?: boolean }>()
</script>

<template>
  <article class="opportunity card" :class="{ compact }">
    <div class="top">
      <div>
        <p class="leg small">
          <AppIcon name="route" :size="14" /> Tramo coincidente: {{ opportunity.legLabel }}
          <span v-if="!compact" class="muted">· Ref. {{ opportunity.ref }}</span>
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
        <p v-if="!compact" class="eyebrow">Tarifa aprovechamiento</p>
        <p>
          <span class="price">{{ formatEuros(opportunity.priceCents) }}</span>
          <span class="muted small"> neto est.</span>
        </p>
        <p class="small strong per-pallet">
          {{ formatEuros(opportunity.pricePerPalletCents) }} / palé
        </p>
      </div>
    </div>

    <div class="facts panel small">
      <span>
        <AppIcon name="pallet" :size="16" />
        <strong>{{ opportunity.pallets }} palés {{ opportunity.palletType }}</strong>
        <span class="muted">
          ({{ formatKg(opportunity.weightKg) }} · {{ formatM3(opportunity.volumeM3) }})</span
        >
      </span>
      <span v-if="!compact"><AppIcon name="package" :size="16" /> {{ opportunity.goods }}</span>
      <span>
        <AppIcon name="detour" :size="16" />
        <strong>+{{ formatKm(opportunity.detourM) }}</strong>
        <span class="muted"> (+{{ opportunity.detourMin }} min desvío)</span>
      </span>
    </div>

    <div class="bottom">
      <div class="tags">
        <span v-for="tag in compact ? [] : opportunity.tags" :key="tag" class="tag">{{ tag }}</span>
        <span v-if="compact && opportunity.highlight" class="badge badge-info">{{
          opportunity.highlight
        }}</span>
      </div>
      <div class="actions">
        <RouterLink :to="`/coincidencias/${opportunity.id}`" class="btn btn-link">
          Detalles
        </RouterLink>
        <RouterLink :to="`/coincidencias/${opportunity.id}`" class="btn btn-secondary">
          <AppIcon name="check-circle" :size="16" /> Aceptar carga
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
