<script setup lang="ts">
import { computed } from 'vue'
import { useRoute } from 'vue-router'
import BrandLogo from '@/components/BrandLogo.vue'
import { startLogin } from '@/auth/oidc'

// Pantalla de entrada cuando el login está activo: login o registro en la página del proveedor.
const route = useRoute()
const returnTo = computed(() =>
  typeof route.query.redirect === 'string' && route.query.redirect.startsWith('/')
    ? route.query.redirect
    : '/',
)
</script>

<template>
  <section class="login card">
    <BrandLogo :size="56" />
    <h1>Entra en JunCan</h1>
    <p class="muted">
      Publica tus viajes con hueco libre o encuentra transporte para tu mercancía paletizada.
    </p>
    <button type="button" class="btn btn-primary" @click="startLogin('login', returnTo)">
      Iniciar sesión
    </button>
    <button type="button" class="btn btn-secondary" @click="startLogin('signup', returnTo)">
      Crear cuenta
    </button>
    <p class="muted small">
      Te enviaremos un código por email para verificar tu cuenta. Después darás de alta tu empresa.
    </p>
  </section>
</template>

<style scoped>
.login {
  max-width: 420px;
  margin: 48px auto;
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 16px;
  text-align: center;
}
.login .btn {
  width: 100%;
}
.small {
  font-size: 12px;
}
</style>
