<script setup lang="ts">
import { RouterLink, RouterView } from 'vue-router'
import AppIcon, { type IconName } from '@web/components/AppIcon.vue'
import { activeTrip } from '@web/demo/data'

// Navegación inferior de la app del conductor (maquetas en docs/diseno/movil/).
const tabs: { to: string; label: string; icon: IconName }[] = [
  { to: '/', label: 'Mi viaje', icon: 'truck' },
  { to: '/entrega', label: 'Entrega', icon: 'package' },
]
</script>

<template>
  <header class="topbar">
    <span class="brand-icon"><AppIcon name="truck" :size="20" /></span>
    <div>
      <!-- TODO: nombre y logotipo pendientes (docs/producto/decisiones-abiertas.md) -->
      <p class="brand">[Nombre] <span class="role">Conductor</span></p>
      <p class="sub">{{ activeTrip.plate }} · {{ activeTrip.driver }}</p>
    </div>
  </header>
  <main class="container">
    <RouterView />
  </main>
  <nav class="tabbar" aria-label="Principal">
    <RouterLink v-for="tab in tabs" :key="tab.to" :to="tab.to">
      <AppIcon :name="tab.icon" :size="24" />
      <span>{{ tab.label }}</span>
    </RouterLink>
  </nav>
</template>

<style scoped>
.topbar {
  position: sticky;
  top: 0;
  z-index: 10;
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 10px 16px;
  background: var(--color-primary);
  color: #fff;
}
.brand-icon {
  display: inline-grid;
  place-items: center;
  width: 36px;
  height: 36px;
  border-radius: var(--radius);
  background: var(--color-primary-light);
}
.brand {
  font-weight: 700;
  font-size: 16px;
}
.role {
  margin-left: 4px;
  padding: 1px 8px;
  border-radius: 999px;
  background: rgb(255 255 255 / 0.15);
  font-size: 11px;
  font-weight: 600;
}
.sub {
  font-size: 12px;
  color: #a9c6d8;
}
.container {
  display: grid;
  gap: 16px;
  padding: 16px 16px calc(88px + env(safe-area-inset-bottom));
}
.tabbar {
  position: fixed;
  inset: auto 0 0;
  z-index: 10;
  display: flex;
  padding: 6px 8px calc(6px + env(safe-area-inset-bottom));
  border-top: 1px solid var(--color-border);
  background: var(--color-surface);
}
.tabbar a {
  flex: 1;
  display: grid;
  justify-items: center;
  gap: 2px;
  padding: 6px;
  color: var(--color-text-muted);
  font-size: 12px;
  font-weight: 600;
  text-decoration: none;
}
.tabbar a.router-link-exact-active {
  color: var(--color-primary-light);
}
</style>
