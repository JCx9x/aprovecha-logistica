<script setup lang="ts">
/**
 * Incidencias para el operador (E11-4): las abiertas, de la más antigua a la más reciente. Al
 * resolver se decide qué pasa con el pago retenido: se paga al transportista o se reembolsa al
 * cargador. Si el dinero ya se transfirió, la API no deja reembolsar.
 */
import { onMounted, reactive, ref } from 'vue'
import { RouterLink } from 'vue-router'
import AppIcon from '@/components/AppIcon.vue'
import {
  bookingStatusLabel,
  incidentKindLabel,
  incidentOutcomeLabel,
  listOperatorIncidents,
  resolveIncident,
  type IncidentOutcome,
  type OperatorIncident,
} from '@/api/bookings'
import { formatEuros } from '@/utils/format'
import { formatDateTime } from '@/utils/trip'

const items = ref<OperatorIncident[]>([])
const error = ref('')
const loading = ref(true)
const resolutionById = reactive<Record<string, string>>({})

async function load() {
  loading.value = true
  error.value = ''
  try {
    items.value = await listOperatorIncidents()
  } catch (e) {
    error.value = e instanceof Error ? e.message : String(e)
  } finally {
    loading.value = false
  }
}

async function resolve(item: OperatorIncident, outcome: IncidentOutcome) {
  const resolution = resolutionById[item.incident.id]?.trim()
  if (!resolution) {
    error.value = 'Explica la resolución antes de continuar.'
    return
  }
  error.value = ''
  try {
    await resolveIncident(item.incident.id, outcome, resolution)
    delete resolutionById[item.incident.id]
    await load()
  } catch (e) {
    error.value = e instanceof Error ? e.message : String(e)
  }
}

onMounted(load)
</script>

<template>
  <div class="page-head">
    <div>
      <p class="eyebrow">Backoffice</p>
      <h1>Incidencias abiertas</h1>
      <p class="muted">
        Mientras una incidencia está abierta, el pago al transportista se retiene.
      </p>
    </div>
    <button class="btn" type="button" :disabled="loading" @click="load">Actualizar</button>
  </div>

  <p v-if="error" class="error" role="alert">{{ error }}</p>
  <div v-if="loading" class="card muted">Cargando incidencias…</div>
  <div v-else-if="items.length === 0" class="card empty-state">
    <AppIcon name="check-circle" :size="32" />
    <h2>Sin incidencias abiertas</h2>
    <p class="muted">No hay ninguna operación pendiente de revisar.</p>
  </div>
  <div v-else class="review-list">
    <article v-for="item in items" :key="item.incident.id" class="card review-card">
      <div class="review-heading">
        <div>
          <p class="eyebrow">{{ incidentKindLabel[item.incident.kind] }}</p>
          <h2>{{ item.route }}</h2>
          <p class="muted">
            Abierta por el
            {{ item.incident.openedBy === 'carrier' ? 'transportista' : 'cargador' }} el
            {{ formatDateTime(item.incident.createdAt) }}
          </p>
        </div>
        <span class="badge badge-warning">{{ bookingStatusLabel[item.bookingStatus] }}</span>
      </div>
      <p>{{ item.incident.description }}</p>
      <dl class="details">
        <div>
          <dt>Transportista</dt>
          <dd>{{ item.carrier.legalName }}</dd>
        </div>
        <div>
          <dt>Cargador</dt>
          <dd>{{ item.shipper.legalName }}</dd>
        </div>
        <div>
          <dt>Precio</dt>
          <dd>{{ formatEuros(item.priceCents, true) }}</dd>
        </div>
        <div>
          <dt>Reserva</dt>
          <dd>{{ item.bookingId.slice(0, 8) }}</dd>
        </div>
      </dl>
      <label class="field"
        >Resolución
        <input
          v-model="resolutionById[item.incident.id]"
          placeholder="Qué se ha comprobado y qué se decide"
        />
      </label>
      <div class="review-actions">
        <button class="btn btn-secondary" type="button" @click="resolve(item, 'release')">
          {{ incidentOutcomeLabel.release }}
        </button>
        <button class="btn btn-danger-soft" type="button" @click="resolve(item, 'refund')">
          {{ incidentOutcomeLabel.refund }}
        </button>
      </div>
    </article>
  </div>
  <p class="small muted">
    <RouterLink to="/operador/verificacion">Revisión de empresas</RouterLink>
  </p>
</template>

<style scoped>
.review-list {
  display: grid;
  gap: 16px;
  margin-bottom: 16px;
}
.review-card {
  display: grid;
  gap: 12px;
}
.review-heading {
  display: flex;
  justify-content: space-between;
  gap: 16px;
  align-items: flex-start;
}
.details {
  display: flex;
  flex-wrap: wrap;
  gap: 24px;
  margin: 0;
  padding: 12px;
  background: var(--color-surface-alt);
  border-radius: var(--radius);
}
.details div {
  min-width: 140px;
}
.details dt {
  color: var(--color-text-muted);
  font-size: 12px;
}
.details dd {
  margin: 2px 0 0;
  font-weight: 600;
}
.review-actions {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}
.empty-state {
  display: grid;
  justify-items: center;
  gap: 8px;
  padding: 48px 24px;
  text-align: center;
  color: var(--color-free-text);
}
@media (max-width: 700px) {
  .review-heading {
    flex-direction: column;
  }
}
</style>
