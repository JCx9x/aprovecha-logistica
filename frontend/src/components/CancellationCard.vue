<script setup lang="ts">
/**
 * Cancelación de una reserva (E9-4), solo antes de la recogida. Antes de cancelar se enseña lo
 * que pasa con el dinero según la política: gratis para el transportista y para el cargador
 * hasta 24 h antes de la recogida; después, el cargador pierde una parte que cobra el
 * transportista.
 */
import { computed, ref } from 'vue'
import AppIcon from './AppIcon.vue'
import { cancelBooking, type Booking } from '../api/bookings'
import { formatEuros } from '../utils/format'
import { formatDateTime } from '../utils/trip'

const props = defineProps<{ orgId: string; booking: Booking }>()
const emit = defineEmits<{ changed: [booking: Booking] }>()

const confirming = ref(false)
const reason = ref('')
const busy = ref(false)
const error = ref('')

const c = computed(() => props.booking.cancellation)
const cancelled = computed(() => props.booking.status === 'cancelled')
const byMe = computed(() => c.value.cancelledBy === props.booking.myRole)

/** Lo que pasa con el dinero si la empresa activa cancela ahora. */
const consequence = computed(() => {
  const b = props.booking
  if (b.myRole === 'carrier') {
    return 'El cargador recuperará todo lo que haya pagado.'
  }
  if (c.value.feeCents > 0) {
    return (
      `Ya ha pasado el plazo de cancelación gratuita: se te reembolsará el precio menos ` +
      `${formatEuros(c.value.feeCents, true)}, que cobrará el transportista como compensación.`
    )
  }
  return c.value.freeUntil
    ? `Cancelación gratuita hasta el ${formatDateTime(c.value.freeUntil)}: se te reembolsará todo.`
    : 'Se te reembolsará todo lo pagado.'
})

async function cancel() {
  busy.value = true
  error.value = ''
  try {
    emit('changed', await cancelBooking(props.orgId, props.booking.id, reason.value))
    confirming.value = false
  } catch (e) {
    error.value = e instanceof Error ? e.message : String(e)
  } finally {
    busy.value = false
  }
}
</script>

<template>
  <section v-if="cancelled || c.canCancel" class="card cancellation">
    <template v-if="cancelled">
      <div class="row">
        <h2>Reserva cancelada</h2>
        <span class="badge badge-error">Cancelada</span>
      </div>
      <p class="small">
        {{
          byMe
            ? 'La cancelaste'
            : `La canceló el ${c.cancelledBy === 'carrier' ? 'transportista' : 'cargador'}`
        }}
        el {{ formatDateTime(c.cancelledAt)
        }}<template v-if="c.reason">: «{{ c.reason }}»</template>.
      </p>
      <p class="small muted">
        <template v-if="c.feeCents > 0">
          Cancelación fuera de plazo: el transportista cobra
          {{ formatEuros(c.feeCents, true) }} de compensación y el resto se reembolsa al cargador.
        </template>
        <template v-else>Si el cargador había pagado, se le reembolsa todo.</template>
      </p>
    </template>

    <template v-else>
      <h2>Cancelar la reserva</h2>
      <p class="small muted">{{ consequence }}</p>
      <template v-if="confirming">
        <label class="field"
          >Motivo (opcional)
          <input v-model="reason" maxlength="500" placeholder="Por qué cancelas" />
        </label>
        <div class="actions">
          <button class="btn btn-danger-soft" type="button" :disabled="busy" @click="cancel">
            Confirmar cancelación
          </button>
          <button class="btn btn-link" type="button" :disabled="busy" @click="confirming = false">
            No cancelar
          </button>
        </div>
      </template>
      <button v-else class="btn btn-danger-soft" type="button" @click="confirming = true">
        <AppIcon name="alert" :size="16" /> Cancelar reserva
      </button>
    </template>
    <p v-if="error" class="error small" role="alert">{{ error }}</p>
  </section>
</template>

<style scoped>
.cancellation {
  display: grid;
  gap: 12px;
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
