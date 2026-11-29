<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { RouterLink, useRoute, useRouter } from 'vue-router'
import AppIcon from '@/components/AppIcon.vue'
import OpportunityCard from '@/components/OpportunityCard.vue'
import { listShipmentMatches, searchMatches, type Match } from '@/api/matches'
import {
  cancelShipment,
  getShipment,
  listShipments,
  publishShipment,
  shipmentStatusLabel,
  type Shipment,
  type ShipmentSummary,
} from '@/api/shipments'
import { useSessionStore } from '@/stores/session'
import { formatEuros, formatKg, formatM3 } from '@/utils/format'
import { toOpportunity } from '@/utils/opportunity'
import { formatDateTime } from '@/utils/trip'

const session = useSessionStore()
const route = useRoute()
const router = useRouter()

const shipments = ref<ShipmentSummary[]>([])
const selected = ref<Shipment | null>(null)
const matches = ref<Match[]>([])
const loading = ref(true)
const busy = ref(false)
const error = ref('')

const selectedId = computed(() => (route.query.id as string | undefined) ?? shipments.value[0]?.id)

async function run(action: () => Promise<void>) {
  error.value = ''
  try {
    await action()
  } catch (e) {
    error.value = e instanceof Error ? e.message : String(e)
  }
}

async function loadList() {
  loading.value = true
  await run(async () => {
    await session.ensureLoaded()
    shipments.value = session.orgId && session.isShipper ? await listShipments(session.orgId) : []
  })
  loading.value = false
}

async function loadSelected() {
  selected.value = null
  matches.value = []
  const orgId = session.orgId
  const id = selectedId.value
  if (!orgId || !id) return
  await run(async () => {
    selected.value = await getShipment(orgId, id)
    matches.value = await listShipmentMatches(orgId, id)
  })
}

watch(() => session.orgId, loadList, { immediate: true })
watch(selectedId, loadSelected, { immediate: true })

function refreshSummary(s: Shipment) {
  selected.value = s
  const row = shipments.value.find((r) => r.id === s.id)
  if (row) row.status = s.status
}

const searchDone = ref(false)
const act = (kind: 'publish' | 'search' | 'cancel') =>
  run(async () => {
    const orgId = session.orgId
    const s = selected.value
    if (!orgId || !s) return
    busy.value = true
    try {
      if (kind === 'publish') refreshSummary(await publishShipment(orgId, s.id))
      if (kind === 'cancel') refreshSummary(await cancelShipment(orgId, s.id))
      if (kind === 'search' || kind === 'publish') {
        matches.value = await searchMatches(orgId, s.id)
        searchDone.value = true
        refreshSummary(await getShipment(orgId, s.id))
      }
    } finally {
      busy.value = false
    }
  })

const opportunities = computed(() => matches.value.map((m) => toOpportunity(m, 'shipper')))
const canSearch = computed(() => ['open', 'matched'].includes(selected.value?.status ?? ''))
const canCancel = computed(() =>
  ['draft', 'open', 'matched'].includes(selected.value?.status ?? ''),
)
</script>

<template>
  <div class="page-head">
    <div>
      <h1>Mis envíos</h1>
      <p class="muted">
        Mercancías de {{ session.org?.legalName ?? 'tu empresa' }} y camiones compatibles.
      </p>
    </div>
    <RouterLink to="/envios/nuevo" class="btn btn-primary">
      <AppIcon name="plus" :size="16" /> Publicar mercancía
    </RouterLink>
  </div>

  <p v-if="error" class="error" role="alert">{{ error }}</p>
  <p v-if="loading" class="muted">Cargando…</p>
  <p v-else-if="!session.isShipper" class="card muted">
    Solo las empresas cargadoras publican mercancía. Cambia de empresa o da de alta una en
    <RouterLink to="/empresas">Empresas y vehículos</RouterLink>.
  </p>
  <p v-else-if="shipments.length === 0" class="card muted">
    Todavía no has publicado ninguna mercancía.
  </p>
  <div v-else class="layout">
    <ul class="list">
      <li v-for="s in shipments" :key="s.id">
        <button
          type="button"
          class="card item"
          :aria-pressed="s.id === selectedId"
          @click="router.replace({ query: { id: s.id } })"
        >
          <span class="strong">{{ s.pickupAddress }} → {{ s.dropoffAddress }}</span>
          <span class="small muted"
            >{{ formatDateTime(s.pickupFrom) }} · {{ s.totalPositions }} palés</span
          >
          <span class="badge">{{ shipmentStatusLabel[s.status] }}</span>
        </button>
      </li>
    </ul>

    <section v-if="selected" class="stack">
      <article class="card detail">
        <div class="detail-head">
          <div>
            <h2>{{ selected.pickup.address }} → {{ selected.dropoff.address }}</h2>
            <p class="small">
              <span class="badge badge-dot">{{ shipmentStatusLabel[selected.status] }}</span>
            </p>
          </div>
          <div class="detail-actions">
            <button
              v-if="selected.status === 'draft'"
              type="button"
              class="btn btn-dark"
              :disabled="busy"
              @click="act('publish')"
            >
              Publicar y buscar camiones
            </button>
            <button
              v-if="canSearch"
              type="button"
              class="btn btn-secondary"
              :disabled="busy"
              @click="act('search')"
            >
              <AppIcon name="search" :size="16" /> Buscar camiones compatibles
            </button>
            <button
              v-if="canCancel"
              type="button"
              class="btn btn-link danger"
              :disabled="busy"
              @click="act('cancel')"
            >
              Cancelar
            </button>
          </div>
        </div>
        <dl class="kv small">
          <dt>Recogida</dt>
          <dd>
            {{ formatDateTime(selected.pickup.from) }} - {{ formatDateTime(selected.pickup.to) }}
          </dd>
          <dt>Entrega</dt>
          <dd>
            {{ formatDateTime(selected.dropoff.from) }} - {{ formatDateTime(selected.dropoff.to) }}
          </dd>
          <dt>Carga</dt>
          <dd>
            {{ selected.totalPositions }} posiciones · {{ formatKg(selected.totalWeightKg) }} ·
            {{ formatM3(Number(selected.totalVolumeM3)) }}
          </dd>
          <dt>Precio orientativo</dt>
          <dd>
            {{
              selected.targetPriceCents != null
                ? formatEuros(selected.targetPriceCents)
                : 'A negociar'
            }}
          </dd>
          <template v-if="selected.notes">
            <dt>Notas</dt>
            <dd>{{ selected.notes }}</dd>
          </template>
        </dl>
        <p v-for="w in selected.warnings" :key="w" class="notice small">{{ w }}</p>
      </article>

      <h2 class="eyebrow-title">
        <AppIcon name="truck" /> Camiones compatibles ({{ opportunities.length }})
      </h2>
      <OpportunityCard
        v-for="o in opportunities"
        :key="o.matchId"
        :opportunity="o"
        side="shipper"
        compact
      />
      <p v-if="opportunities.length === 0" class="card muted">
        {{
          searchDone
            ? 'No hay viajes compatibles ahora mismo. Prueba más tarde: los transportistas publican viajes a diario.'
            : selected.status === 'draft'
              ? 'Publica la mercancía para buscar camiones con hueco en tu trayecto.'
              : 'Pulsa «Buscar camiones compatibles» para lanzar la búsqueda.'
        }}
      </p>
    </section>
  </div>
</template>

<style scoped>
.layout {
  display: grid;
  grid-template-columns: 320px minmax(0, 1fr);
  gap: 16px;
  align-items: start;
}
.list {
  list-style: none;
  margin: 0;
  padding: 0;
  display: grid;
  gap: 8px;
}
.item {
  display: grid;
  gap: 4px;
  justify-items: start;
  width: 100%;
  text-align: left;
  font: inherit;
  cursor: pointer;
}
.item[aria-pressed='true'] {
  border-color: var(--color-primary-light);
  box-shadow: inset 3px 0 0 var(--color-primary-light);
}
.detail {
  display: grid;
  gap: 12px;
}
.detail-head {
  display: flex;
  flex-wrap: wrap;
  justify-content: space-between;
  gap: 12px;
}
.detail-head h2 {
  margin: 0 0 4px;
}
.detail-actions {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  align-items: center;
}
.kv {
  display: grid;
  grid-template-columns: max-content 1fr;
  gap: 6px 16px;
  margin: 0;
}
.kv dt {
  color: var(--color-text-muted);
}
.kv dd {
  margin: 0;
  font-weight: 600;
}
.eyebrow-title {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 16px;
}
.notice {
  margin: 0;
  padding: 8px 12px;
  border-radius: var(--radius);
  background: var(--color-warning-soft);
}
.danger {
  color: var(--color-error);
}

@media (max-width: 960px) {
  .layout {
    grid-template-columns: 1fr;
  }
}
</style>
