<script setup lang="ts">
/**
 * Cuenta de cobros del transportista (E9-1): alta en Stripe Connect Express. Stripe aloja el
 * formulario, verifica la identidad y la cuenta bancaria y vuelve a esta pantalla
 * (`?stripe=return`, o `?stripe=refresh` si el enlace caducó y hay que pedir otro).
 */
import { onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import {
  createDashboardLink,
  createOnboardingLink,
  getPayoutAccount,
  redirectTo,
  type PayoutAccount,
} from '../api/payments'

const props = defineProps<{ orgId: string }>()
const route = useRoute()
const router = useRouter()

const account = ref<PayoutAccount | null>(null)
const busy = ref(false)
const error = ref('')

const statusLabel: Record<PayoutAccount['status'], string> = {
  disabled: 'No disponible',
  not_connected: 'Sin activar',
  pending: 'En revisión',
  active: 'Activa',
}
const statusBadge: Record<PayoutAccount['status'], string> = {
  disabled: '',
  not_connected: 'badge-warning',
  pending: 'badge-warning',
  // el verde se reserva para la capacidad libre
  active: 'badge-info',
}

async function load() {
  error.value = ''
  try {
    account.value = await getPayoutAccount(props.orgId)
  } catch (e) {
    error.value = e instanceof Error ? e.message : String(e)
  }
}

async function go(link: (orgId: string) => Promise<{ url: string }>) {
  busy.value = true
  error.value = ''
  try {
    redirectTo((await link(props.orgId)).url)
  } catch (e) {
    error.value = e instanceof Error ? e.message : String(e)
    busy.value = false
  }
}

onMounted(async () => {
  const back = route.query.stripe
  if (back) await router.replace({ query: { ...route.query, stripe: undefined } })
  // El enlace de alta caducó: se pide otro y se vuelve a Stripe
  if (back === 'refresh') await go(createOnboardingLink)
  else await load()
})
watch(() => props.orgId, load)
</script>

<template>
  <section class="card payout-card">
    <div class="section-heading">
      <div>
        <p class="eyebrow">Cobros</p>
        <h2>Cuenta de cobros</h2>
      </div>
      <span v-if="account" class="badge" :class="statusBadge[account.status]">
        {{ statusLabel[account.status] }}
      </span>
    </div>

    <p v-if="!account" class="muted">Cargando…</p>
    <p v-else-if="account.status === 'disabled'" class="muted">
      Los pagos con Stripe no están activos en este entorno: las reservas se acuerdan sin cobro en
      la plataforma.
    </p>
    <template v-else>
      <p class="muted">
        Los cargadores pagan en la plataforma y Stripe retiene el importe hasta la entrega; entonces
        recibes el precio menos la comisión de JunCan. Stripe verifica los datos de la empresa y la
        cuenta bancaria. Hace falta tener la cuenta activa para que te acepten ofertas.
      </p>
      <p v-if="account.status === 'pending'" class="small muted">
        {{
          account.detailsSubmitted
            ? 'Stripe está revisando tus datos; te avisará si necesita algo más.'
            : 'Te falta completar el alta en Stripe.'
        }}
      </p>
      <div class="actions">
        <button
          v-if="account.status !== 'active'"
          class="btn btn-secondary"
          type="button"
          :disabled="busy"
          @click="go(createOnboardingLink)"
        >
          {{
            account.status === 'not_connected'
              ? 'Activar cobros con Stripe'
              : 'Continuar el alta en Stripe'
          }}
        </button>
        <button
          v-if="account.detailsSubmitted"
          class="btn btn-secondary"
          type="button"
          :disabled="busy"
          @click="go(createDashboardLink)"
        >
          Ver mis cobros en Stripe
        </button>
      </div>
    </template>
    <p v-if="error" class="error small" role="alert">{{ error }}</p>
  </section>
</template>

<style scoped>
.payout-card {
  display: grid;
  gap: 12px;
  align-content: start;
}
.section-heading {
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
  gap: 12px;
}
.actions {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}
</style>
