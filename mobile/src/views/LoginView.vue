<script setup lang="ts">
import { authEnabled, isLoggedIn, startLogin } from '../auth/oidc'
</script>
<template>
  <section class="card login-card">
    <p class="eyebrow">JunCan Conductor</p>
    <h1>Entra para ver tu viaje</h1>
    <p v-if="!authEnabled" class="auth-notice">El login está desactivado en este entorno. La app funciona en modo abierto.</p>
    <p v-else class="muted">Usaremos el navegador del sistema para identificarte de forma segura.</p>
    <button v-if="authEnabled && !isLoggedIn" class="btn btn-primary" type="button" @click="startLogin('/')">Iniciar sesión</button>
  </section>
</template>
<style scoped>
.login-card { display: grid; gap: 12px; }
.auth-notice { padding: 12px; border: 1px solid var(--color-accent); background: #fff7ed; color: #9a3412; border-radius: var(--radius); }
</style>
