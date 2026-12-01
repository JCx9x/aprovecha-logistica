<script setup lang="ts">
/**
 * Pago de una reserva (E9-2): el cargador paga en Stripe Checkout, Stripe retiene el importe y,
 * con la prueba de entrega, se transfiere al transportista el precio menos la comisión.
 */
import { computed, ref } from 'vue'
import AppIcon from './AppIcon.vue'
import { redirectTo, startCheckout, type BookingPayment } from '../api/payments'
import { formatEuros } from '../utils/format'
import { formatDateTime } from '../utils/trip'

const props = defineProps<{
  orgId: string
  bookingId: string
  myRole: 'carrier' | 'shipper'
  priceCents: number
  payment: BookingPayment | null
  /** Vuelta de Stripe Checkout (`?pago=ok` o `?pago=cancelado`). */
  returned?: string
}>()

const busy = ref(false)
const error = ref('')

const label = computed(() => {
  const p = props.payment
  if (!p?.paymentsEnabled) return 'Cobro fuera de JunCan'
  switch (p.status) {
    case 'held':
      return 'Pagado · retenido'
    case 'released':
      return 'Transferido'
    case 'refunded':
      return 'Reembolsado'
    case 'failed':
      return 'Pago fallido'
    default:
      return 'Pendiente de pago'
  }
})

async function pay() {
  busy.value = true
  error.value = ''
  try {
    const { url } = await startCheckout(props.orgId, props.bookingId)
    redirectTo(url)
  } catch (e) {
    error.value = e instanceof Error ? e.message : String(e)
    busy.value = false
  }
}
</script>

<template>
  <section class="card payment">
    <div class="row">
      <span class="badge badge-info"><AppIcon name="shield" :size="14" /> Precio pactado</span>
      <span class="eyebrow">{{ label }}</span>
    </div>
    <div class="panel row">
      <span class="muted">Importe (IVA no incl.)</span>
      <span class="price">{{ formatEuros(payment?.amountCents ?? priceCents, true) }}</span>
    </div>

    <template v-if="payment?.paymentsEnabled">
      <p v-if="payment.feeCents" class="small muted">
        Comisión de JunCan (a cargo del transportista):
        {{ formatEuros(payment.feeCents, true) }}.
        <template v-if="myRole === 'carrier'">
          Recibes {{ formatEuros(payment.carrierAmountCents, true) }}.
        </template>
      </p>

      <p
        v-if="returned === 'ok' && payment.status !== 'held' && payment.status !== 'released'"
        class="small"
      >
        Estamos confirmando el pago con Stripe; puede tardar unos segundos.
      </p>
      <p v-else-if="returned === 'cancelado' && payment.canPay" class="small muted">
        Has salido de la página de pago sin pagar.
      </p>

      <p v-if="payment.blockedByIncident" class="small" role="status">
        <AppIcon name="alert" :size="14" /> Hay una incidencia abierta: el pago queda retenido hasta
        que JunCan la resuelva.
      </p>
      <p v-else-if="payment.status === 'held' && payment.releaseAfter" class="small">
        <AppIcon name="check" :size="14" /> Entregado. El importe se transferirá al transportista a
        partir del {{ formatDateTime(payment.releaseAfter) }}, si nadie abre una incidencia antes.
      </p>
      <p v-else-if="payment.status === 'held'" class="small">
        <AppIcon name="check" :size="14" /> Pagado el {{ formatDateTime(payment.heldAt) }}. Stripe
        retiene el importe y lo transferirá al transportista cuando se registre la entrega.
      </p>
      <p v-else-if="payment.status === 'released'" class="small">
        <AppIcon name="check" :size="14" /> Transferido al transportista el
        {{ formatDateTime(payment.releasedAt) }}.
      </p>
      <p v-else-if="payment.status === 'refunded'" class="small muted">
        Reembolsados {{ formatEuros(payment.refundedCents, true) }} al cargador el
        {{ formatDateTime(payment.refundedAt) }}.
        <template v-if="payment.refundedCents < payment.amountCents">
          El resto lo cobra el transportista como compensación por la cancelación.
        </template>
      </p>
      <p v-else-if="myRole === 'carrier'" class="small muted">
        El cargador pagará en la plataforma; cobrarás cuando registres la entrega con su prueba.
      </p>

      <p
        v-if="payment.failureReason && !payment.blockedByIncident"
        class="error small"
        role="alert"
      >
        {{ payment.failureReason }}
      </p>
      <button
        v-if="payment.canPay"
        class="btn btn-primary"
        type="button"
        :disabled="busy"
        @click="pay"
      >
        <AppIcon name="euro" :size="16" /> Pagar
        {{ formatEuros(payment.amountCents, true) }}
      </button>
      <p v-if="payment.canPay" class="small muted">
        Pago seguro con Stripe (modo de pruebas). El dinero no se transfiere al transportista hasta
        la entrega.
      </p>
    </template>
    <p v-else class="small muted">
      El pago con custodia hasta la entrega todavía no está disponible en la plataforma.
    </p>
    <p v-if="error" class="error small" role="alert">{{ error }}</p>
  </section>
</template>

<style scoped>
.payment {
  display: grid;
  gap: 12px;
}
.row {
  display: flex;
  flex-wrap: wrap;
  justify-content: space-between;
  align-items: center;
  gap: 8px;
}
</style>
