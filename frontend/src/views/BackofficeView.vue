<script setup lang="ts">
/**
 * Backoffice del operador (E5-1, E5-2): viajes y mercancías abiertos de todas las empresas en
 * lista y mapa, con filtros por corredor y fecha. Al elegir un viaje y una mercancía se puede
 * crear una coincidencia manual, que las dos partes negocian como cualquier otra.
 */
import { computed, onMounted, reactive, ref } from 'vue'
import AppIcon from '@/components/AppIcon.vue'
import OperatorMap from '@/components/OperatorMap.vue'
import OperatorNav from '@/components/OperatorNav.vue'
import {
  createManualMatch,
  listOperatorShipments,
  listOperatorTrips,
  type OperatorShipment,
  type OperatorTrip,
} from '@/api/backoffice'
import { shipmentStatusLabel } from '@/api/shipments'
import { tripStatusLabel } from '@/api/trips'
import { formatEuros, formatKg } from '@/utils/format'
import { formatDateTime } from '@/utils/trip'

const filter = reactive({ corridor: '', from: '', to: '' })
const trips = ref<OperatorTrip[]>([])
const shipments = ref<OperatorShipment[]>([])
const loading = ref(true)
const error = ref('')
const selectedTrip = ref<string | null>(null)
const selectedShipment = ref<string | null>(null)
const busy = ref(false)
const created = ref('')

async function load() {
  loading.value = true
  error.value = ''
  try {
    const f = { corridor: filter.corridor.trim(), from: filter.from, to: filter.to }
    ;[trips.value, shipments.value] = await Promise.all([
      listOperatorTrips(f),
      listOperatorShipments(f),
    ])
  } catch (e) {
    error.value = e instanceof Error ? e.message : String(e)
  } finally {
    loading.value = false
  }
}

const trip = computed(() => trips.value.find((t) => t.id === selectedTrip.value) ?? null)
const shipment = computed(
  () => shipments.value.find((s) => s.id === selectedShipment.value) ?? null,
)

async function propose() {
  if (!trip.value || !shipment.value) return
  busy.value = true
  error.value = ''
  created.value = ''
  try {
    await createManualMatch(trip.value.id, shipment.value.id)
    created.value =
      `Coincidencia creada: ${shipment.value.pickupAddress} → ${shipment.value.dropoffAddress} ` +
      `en el viaje de ${trip.value.orgName}. Las dos partes ya la ven para negociar.`
    selectedShipment.value = null
    await load()
  } catch (e) {
    error.value = e instanceof Error ? e.message : String(e)
  } finally {
    busy.value = false
  }
}

onMounted(load)
</script>

<template>
  <div class="page-head">
    <div>
      <p class="eyebrow">Backoffice</p>
      <h1>Viajes y mercancías abiertos</h1>
      <p class="muted">Elige un viaje y una mercancía para proponerles una coincidencia.</p>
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
    <button class="btn btn-secondary" type="submit" :disabled="loading">Filtrar</button>
  </form>

  <p v-if="error" class="error" role="alert">{{ error }}</p>
  <p v-if="created" class="card success" role="status">
    <AppIcon name="check-circle" :size="18" /> {{ created }}
  </p>

  <div class="layout">
    <section class="card map-card">
      <OperatorMap
        :trips="trips"
        :shipments="shipments"
        :selected-trip="selectedTrip"
        :selected-shipment="selectedShipment"
        @select-trip="(id) => (selectedTrip = id)"
        @select-shipment="(id) => (selectedShipment = id)"
      />
      <p class="small muted legend">
        <span class="key trip-key" /> Viajes <span class="key shipment-key" /> Mercancías · Mapa
        esquemático hasta tener mapas reales.
      </p>
      <div class="proposal panel">
        <p class="small">
          <strong>Viaje:</strong>
          {{
            trip
              ? `${trip.originAddress} → ${trip.destinationAddress} (${trip.orgName})`
              : 'sin elegir'
          }}
        </p>
        <p class="small">
          <strong>Mercancía:</strong>
          {{
            shipment
              ? `${shipment.pickupAddress} → ${shipment.dropoffAddress} (${shipment.orgName})`
              : 'sin elegir'
          }}
        </p>
        <button
          class="btn btn-primary"
          type="button"
          :disabled="!trip || !shipment || busy"
          @click="propose"
        >
          Crear coincidencia
        </button>
      </div>
    </section>

    <div class="lists">
      <section class="card">
        <h2>Viajes ({{ trips.length }})</h2>
        <p v-if="loading" class="muted">Cargando…</p>
        <p v-else-if="!trips.length" class="muted">No hay viajes abiertos con estos filtros.</p>
        <ul class="items">
          <li v-for="t in trips" :key="t.id">
            <button
              type="button"
              class="item"
              :class="{ selected: t.id === selectedTrip }"
              :aria-pressed="t.id === selectedTrip"
              @click="selectedTrip = t.id"
            >
              <span class="strong">{{ t.originAddress }} → {{ t.destinationAddress }}</span>
              <span class="small muted">
                {{ t.orgName }} · {{ formatDateTime(t.departureAt) }} ·
                {{ tripStatusLabel[t.status] }}
              </span>
              <span class="small free"
                >{{ t.minFreePositions }} posiciones libres en todo el viaje</span
              >
            </button>
          </li>
        </ul>
      </section>

      <section class="card">
        <h2>Mercancías ({{ shipments.length }})</h2>
        <p v-if="!loading && !shipments.length" class="muted">
          No hay mercancías abiertas con estos filtros.
        </p>
        <ul class="items">
          <li v-for="s in shipments" :key="s.id">
            <button
              type="button"
              class="item"
              :class="{ selected: s.id === selectedShipment }"
              :aria-pressed="s.id === selectedShipment"
              @click="selectedShipment = s.id"
            >
              <span class="strong">{{ s.pickupAddress }} → {{ s.dropoffAddress }}</span>
              <span class="small muted">
                {{ s.orgName }} · recogida {{ formatDateTime(s.pickupFrom) }} ·
                {{ shipmentStatusLabel[s.status] }}
              </span>
              <span class="small">
                {{ s.totalPositions }} palés · {{ formatKg(s.totalWeightKg) }}
                <template v-if="s.targetPriceCents">
                  · {{ formatEuros(s.targetPriceCents) }} orientativo</template
                >
              </span>
            </button>
          </li>
        </ul>
      </section>
    </div>
  </div>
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
.success {
  display: flex;
  align-items: center;
  gap: 8px;
  color: var(--color-free-text);
}
.layout {
  display: grid;
  grid-template-columns: minmax(0, 1.2fr) minmax(0, 1fr);
  gap: 16px;
  align-items: start;
}
.map-card,
.proposal,
.lists {
  display: grid;
  gap: 12px;
}
.legend {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 6px;
}
.key {
  display: inline-block;
  width: 18px;
  height: 0;
  border-top: 3px solid var(--color-primary-light);
}
.shipment-key {
  border-top: 2px dashed var(--color-text-muted);
}
.items {
  display: grid;
  gap: 8px;
  margin: 0;
  padding: 0;
  list-style: none;
  max-height: 360px;
  overflow-y: auto;
}
.item {
  display: grid;
  gap: 2px;
  width: 100%;
  padding: 10px 12px;
  border: 1px solid var(--color-border);
  border-radius: var(--radius);
  background: var(--color-surface);
  text-align: left;
  font: inherit;
  cursor: pointer;
}
.item.selected {
  border-color: var(--color-primary-light);
  background: var(--color-primary-soft);
}
.free {
  color: var(--color-free-text);
}
@media (max-width: 960px) {
  .layout {
    grid-template-columns: 1fr;
  }
}
</style>
