<script setup lang="ts">
/**
 * Aceptación expresa de las condiciones legales en la app del conductor (/condiciones). Mismo
 * componente que la web; al aceptar vuelve a la pantalla que pedía.
 */
import { useRoute, useRouter } from 'vue-router'
import LegalAcceptance from '@web/components/LegalAcceptance.vue'
import { useSessionStore } from '@web/stores/session'
import { authEnabled, logout } from '../auth/oidc'
import { useLegalStore } from '@web/stores/legal'

const route = useRoute()
const router = useRouter()
const session = useSessionStore()
const legal = useLegalStore()

async function continueToApp() {
  // La empresa se pidió al abrir la app y la API respondió 428: se vuelve a cargar
  if (session.error) await session.reload()
  const next = typeof route.query.next === 'string' && route.query.next.startsWith('/') ? route.query.next : '/'
  void router.replace(next)
}
</script>

<template>
  <section class="legal-view">
    <p class="eyebrow">JunCan Conductor</p>
    <h1>Condiciones legales</h1>
    <LegalAcceptance @accepted="continueToApp" />
    <button v-if="legal.status && !legal.status.pending" class="btn btn-secondary" type="button" @click="continueToApp">
      Volver
    </button>
    <button v-else-if="authEnabled" class="btn-link" type="button" @click="logout()">No acepto: cerrar sesión</button>
  </section>
</template>

<style scoped>
.legal-view { display: grid; gap: 12px; }
h1 { margin: 0; }
</style>
