<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { handleCallback } from '@/auth/oidc'
import { useSessionStore } from '@/stores/session'

// Vuelta del login (Cognito o Keycloak): canjea el código por los tokens y abre la página pedida.
const router = useRouter()
const session = useSessionStore()
const error = ref('')

onMounted(async () => {
  try {
    const returnTo = await handleCallback(window.location.search)
    await session.reload()
    await router.replace(returnTo)
  } catch (e) {
    error.value = e instanceof Error ? e.message : String(e)
  }
})
</script>

<template>
  <section class="card callback">
    <template v-if="error">
      <h1>No se ha podido iniciar sesión</h1>
      <p class="error" role="alert">{{ error }}</p>
      <RouterLink to="/entrar" class="btn btn-secondary">Volver a intentarlo</RouterLink>
    </template>
    <p v-else class="muted">Iniciando sesión…</p>
  </section>
</template>

<style scoped>
.callback {
  max-width: 420px;
  margin: 48px auto;
  text-align: center;
}
</style>
