<script setup lang="ts">
import { RouterLink, RouterView, useRoute } from 'vue-router'
import AppIcon, { type IconName } from '@web/components/AppIcon.vue'
import BrandLogo from '@web/components/BrandLogo.vue'
import { useSessionStore } from '@web/stores/session'
import { authEnabled, isLoggedIn, logout } from './auth/oidc'

const session = useSessionStore()
const route = useRoute()
if (!authEnabled || isLoggedIn.value) session.ensureLoaded()

// Navegación inferior de la app del conductor (maquetas en docs/diseno/movil/).
const tabs: { to: string; label: string; icon: IconName }[] = [
  { to: '/', label: 'Mi viaje', icon: 'truck' },
  { to: '/entrega', label: 'Entrega', icon: 'package' },
]
</script>

<template>
  <header class="topbar">
    <BrandLogo :size="36" :show-name="false" />
    <div>
      <p class="brand">JunCan <span class="role">Conductor</span></p>
      <p class="sub">{{ session.org?.legalName ?? 'Sin empresa' }}</p>
    </div>
    <button v-if="authEnabled && isLoggedIn" class="logout" type="button" @click="logout()">Salir</button>
  </header>
  <p v-if="!authEnabled" class="auth-notice" role="status">Login desactivado: estás usando el modo abierto local.</p>
  <main class="container">
    <RouterView />
  </main>
  <nav v-if="!route.meta.bare" class="tabbar" aria-label="Principal">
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
.logout { margin-left: auto; border: 0; background: transparent; color: #fff; text-decoration: underline; }
.auth-notice { margin: 12px 16px 0; padding: 10px 12px; border: 1px solid var(--color-accent); border-radius: var(--radius); background: #fff7ed; color: #9a3412; font-size: 13px; }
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
