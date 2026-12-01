<script setup lang="ts">
/**
 * Métricas del piloto (E12-1): viajes y mercancías publicados, coincidencias, tasa de cierre,
 * precio medio y tiempo hasta casar, por corredor y fechas (por defecto, los últimos 90 días).
 */
import { computed, onMounted, reactive, ref } from 'vue'
import OperatorNav from '@/components/OperatorNav.vue'
import { getPilotMetrics, type PilotMetrics } from '@/api/backoffice'
import { formatEuros } from '@/utils/format'

const filter = reactive({ corridor: '', from: '', to: '' })
const metrics = ref<PilotMetrics | null>(null)
const loading = ref(true)
const error = ref('')

async function load() {
  loading.value = true
  error.value = ''
  try {
    metrics.value = await getPilotMetrics({
      corridor: filter.corridor.trim(),
      from: filter.from,
      to: filter.to,
    })
  } catch (e) {
    error.value = e instanceof Error ? e.message : String(e)
  } finally {
    loading.value = false
  }
}

const day = (iso: string) =>
  new Date(`${iso}T00:00:00Z`).toLocaleDateString('es-ES', { timeZone: 'UTC' })
const number = (n: number) => n.toLocaleString('es-ES')

const tiles = computed(() => {
  const m = metrics.value
  if (!m) return []
  return [
    { label: 'Viajes publicados', value: number(m.tripsPublished) },
    { label: 'Mercancías publicadas', value: number(m.shipmentsPublished) },
    {
      label: 'Coincidencias',
      value: number(m.matches),
      detail: m.manualMatches ? `${number(m.manualMatches)} manuales` : '',
    },
    {
      label: 'Reservas',
      value: number(m.bookings),
      detail: [
        m.deliveredBookings ? `${number(m.deliveredBookings)} entregadas` : '',
        m.cancelledBookings ? `${number(m.cancelledBookings)} canceladas` : '',
      ]
        .filter(Boolean)
        .join(' · '),
    },
    {
      label: 'Tasa de cierre',
      value:
        m.closeRate == null
          ? '-'
          : `${(m.closeRate * 100).toLocaleString('es-ES', { maximumFractionDigits: 1 })} %`,
      detail: 'Reservas / coincidencias',
    },
    {
      label: 'Precio medio',
      value: m.avgPriceCents == null ? '-' : formatEuros(m.avgPriceCents),
      detail:
        m.avgPricePerPalletCents == null ? '' : `${formatEuros(m.avgPricePerPalletCents)} por palé`,
    },
    {
      label: 'Tiempo hasta casar',
      value:
        m.avgHoursToMatch == null
          ? '-'
          : `${m.avgHoursToMatch.toLocaleString('es-ES', { maximumFractionDigits: 1 })} h`,
      detail: 'De publicar la mercancía a reservarla',
    },
    { label: 'Incidencias abiertas', value: number(m.openIncidents) },
  ]
})

onMounted(load)
</script>

<template>
  <div class="page-head">
    <div>
      <p class="eyebrow">Backoffice</p>
      <h1>Métricas del piloto</h1>
      <p v-if="metrics" class="muted">
        Del {{ day(metrics.from) }} al {{ day(metrics.to)
        }}<template v-if="metrics.corridor"> · corredor «{{ metrics.corridor }}»</template>
      </p>
    </div>
  </div>
  <OperatorNav />

  <form class="card filters" @submit.prevent="load">
    <label class="field"
      >Corredor
      <input v-model="filter.corridor" placeholder="Ciudad o dirección, p. ej. Sevilla" />
    </label>
    <label class="field">Desde <input v-model="filter.from" type="date" /></label>
    <label class="field">Hasta <input v-model="filter.to" type="date" /></label>
    <button class="btn btn-secondary" type="submit" :disabled="loading">Ver métricas</button>
  </form>

  <p v-if="error" class="error" role="alert">{{ error }}</p>
  <p v-else-if="loading && !metrics" class="card muted">Cargando métricas…</p>
  <dl v-if="metrics" class="tiles">
    <div v-for="t in tiles" :key="t.label" class="card tile">
      <dt class="eyebrow">{{ t.label }}</dt>
      <dd class="value">{{ t.value }}</dd>
      <dd v-if="t.detail" class="small muted">{{ t.detail }}</dd>
    </div>
  </dl>
</template>

<style scoped>
.filters {
  display: flex;
  flex-wrap: wrap;
  align-items: flex-end;
  gap: 12px;
  margin-bottom: 16px;
}
.filters .field:first-child {
  flex: 1;
  min-width: 200px;
}
.tiles {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(200px, 1fr));
  gap: 12px;
  margin: 0;
}
.tile {
  display: grid;
  gap: 4px;
}
.tile dd {
  margin: 0;
}
.value {
  font-size: 28px;
  font-weight: 700;
  color: var(--color-primary);
  font-variant-numeric: tabular-nums;
}
</style>
