<script setup lang="ts">
/** Pestañas del backoffice del operador. */
import { RouterLink } from 'vue-router'
</script>

<template>
  <nav class="operator-nav" aria-label="Backoffice">
    <RouterLink to="/operador/backoffice">Viajes y mercancías</RouterLink>
    <RouterLink to="/operador/metricas">Métricas del piloto</RouterLink>
    <RouterLink to="/operador/verificacion">Revisión de empresas</RouterLink>
    <RouterLink to="/operador/ajustes">Ajustes</RouterLink>
    <RouterLink to="/operador/condiciones">Condiciones legales</RouterLink>
  </nav>
</template>

<style scoped>
.operator-nav {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  margin-bottom: 16px;
}
.operator-nav a {
  padding: 6px 12px;
  border-radius: 999px;
  background: var(--color-surface-alt);
  color: var(--color-primary);
  font-weight: 600;
  text-decoration: none;
}
.operator-nav a.router-link-active {
  background: var(--color-primary);
  color: #fff;
}
</style>
