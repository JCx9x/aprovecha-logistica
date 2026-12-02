<script setup lang="ts">
/**
 * Aceptación expresa de las condiciones legales (/condiciones). El guardia del router trae aquí a
 * quien tenga una versión vigente sin aceptar y, al aceptar, vuelve a la pantalla que pedía. Con
 * todo aceptado sirve para volver a leerlas.
 */
import { computed } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import LegalAcceptance from '@/components/LegalAcceptance.vue'
import { useLegalStore } from '@/stores/legal'
import { useSessionStore } from '@/stores/session'
import { authEnabled, logout } from '@/auth/oidc'

const route = useRoute()
const router = useRouter()
const legal = useLegalStore()
const pending = computed(() => legal.status?.pending ?? true)

const session = useSessionStore()

async function continueToApp() {
  // Si algo se pidió antes de aceptar (y la API respondió 428), se vuelve a cargar
  if (session.error) await session.reload()
  const redirect = typeof route.query.redirect === 'string' ? route.query.redirect : '/'
  void router.replace(redirect.startsWith('/') && !redirect.startsWith('//') ? redirect : '/')
}
</script>

<template>
  <div class="legal-page">
    <div class="page-head">
      <div>
        <p class="eyebrow">JunCan</p>
        <h1>Condiciones legales</h1>
      </div>
    </div>
    <LegalAcceptance @accepted="continueToApp" />
    <p class="foot">
      <button v-if="!pending" type="button" class="btn btn-secondary" @click="continueToApp">
        Volver
      </button>
      <button v-else-if="authEnabled" type="button" class="btn-link" @click="logout()">
        No acepto: cerrar sesión
      </button>
    </p>
  </div>
</template>

<style scoped>
.legal-page {
  max-width: 760px;
  margin: 0 auto;
}
.foot {
  margin-top: 16px;
  text-align: center;
}
</style>
