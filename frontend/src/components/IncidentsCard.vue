<script setup lang="ts">
/**
 * Incidencias de una reserva (E11-4). Cualquiera de las dos partes abre una; mientras esté
 * abierta, el pago al transportista queda retenido hasta que el operador de JunCan la resuelva.
 */
import { ref } from 'vue'
import AppIcon from './AppIcon.vue'
import {
  incidentKindLabel,
  incidentOutcomeLabel,
  openIncident,
  type Incident,
  type IncidentKind,
} from '../api/bookings'
import { formatDateTime } from '../utils/trip'

const props = defineProps<{
  orgId: string
  bookingId: string
  myRole: 'carrier' | 'shipper'
  incidents: Incident[]
  /** La reserva sigue viva (ni cancelada ni cerrada). */
  canOpen: boolean
}>()
const emit = defineEmits<{ opened: [] }>()

const kinds = Object.entries(incidentKindLabel) as [IncidentKind, string][]
const formOpen = ref(false)
const kind = ref<IncidentKind>('delay')
const description = ref('')
const busy = ref(false)
const error = ref('')

async function submit() {
  if (!description.value.trim()) {
    error.value = 'Describe qué ha pasado.'
    return
  }
  busy.value = true
  error.value = ''
  try {
    await openIncident(props.orgId, props.bookingId, {
      kind: kind.value,
      description: description.value.trim(),
    })
    formOpen.value = false
    description.value = ''
    emit('opened')
  } catch (e) {
    error.value = e instanceof Error ? e.message : String(e)
  } finally {
    busy.value = false
  }
}

const who = (i: Incident) =>
  i.openedBy === props.myRole ? 'Tú' : i.openedBy === 'carrier' ? 'Transportista' : 'Cargador'
</script>

<template>
  <section v-if="canOpen || incidents.length" class="card incidents">
    <h2>Incidencias</h2>
    <ul v-if="incidents.length" class="list">
      <li v-for="i in incidents" :key="i.id" class="panel">
        <div class="row">
          <span class="strong">{{ incidentKindLabel[i.kind] }}</span>
          <span v-if="i.resolvedAt" class="badge badge-info">Resuelta</span>
          <span v-else class="badge badge-warning">Abierta</span>
        </div>
        <p class="small">{{ i.description }}</p>
        <p class="small muted">{{ who(i) }} · {{ formatDateTime(i.createdAt) }}</p>
        <p v-if="i.resolvedAt" class="small">
          <AppIcon name="check" :size="14" />
          {{ i.outcome ? incidentOutcomeLabel[i.outcome] : ''
          }}<template v-if="i.resolution">: {{ i.resolution }}</template>
        </p>
      </li>
    </ul>

    <form v-if="formOpen" class="form" @submit.prevent="submit">
      <label class="field"
        >Tipo
        <select v-model="kind">
          <option v-for="[value, label] in kinds" :key="value" :value="value">{{ label }}</option>
        </select>
      </label>
      <label class="field"
        >Qué ha pasado
        <textarea v-model="description" rows="3" maxlength="2000" />
      </label>
      <p class="small muted">
        Mientras la incidencia esté abierta, el pago al transportista queda retenido. El equipo de
        JunCan la revisará con las dos partes.
      </p>
      <div class="actions">
        <button class="btn btn-secondary" type="submit" :disabled="busy">Abrir incidencia</button>
        <button class="btn btn-link" type="button" :disabled="busy" @click="formOpen = false">
          Cancelar
        </button>
      </div>
    </form>
    <button v-else-if="canOpen" class="btn btn-secondary" type="button" @click="formOpen = true">
      <AppIcon name="alert" :size="16" /> Abrir una incidencia
    </button>
    <p v-if="error" class="error small" role="alert">{{ error }}</p>
  </section>
</template>

<style scoped>
.incidents,
.form {
  display: grid;
  gap: 12px;
}
.list {
  display: grid;
  gap: 8px;
  margin: 0;
  padding: 0;
  list-style: none;
}
.list li {
  display: grid;
  gap: 4px;
}
.row,
.actions {
  display: flex;
  flex-wrap: wrap;
  justify-content: space-between;
  align-items: center;
  gap: 8px;
}
.actions {
  justify-content: flex-start;
}
</style>
