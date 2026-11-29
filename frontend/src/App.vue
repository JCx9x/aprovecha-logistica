<script setup lang="ts">
import { ref, watch } from 'vue'
import { RouterLink, RouterView, useRoute } from 'vue-router'
import AppIcon from '@/components/AppIcon.vue'
import { myCompany } from '@/demo/data'

const links = [
  { to: '/', label: 'Inicio' },
  { to: '/mapa', label: 'Mapa' },
  { to: '/viajes/demo', label: 'Mis viajes' },
  { to: '/operaciones/demo', label: 'Mis envíos' },
  { to: '/empresas', label: 'Empresas y vehículos' },
]

const menuOpen = ref(false)
const route = useRoute()
watch(
  () => route.fullPath,
  () => (menuOpen.value = false),
)
</script>

<template>
  <header class="topbar">
    <div class="topbar-inner">
      <RouterLink to="/" class="brand">
        <AppIcon name="truck" :size="22" />
        <!-- TODO: nombre y logotipo pendientes (docs/producto/decisiones-abiertas.md) -->
        [Nombre]
      </RouterLink>
      <button
        class="menu-toggle"
        :aria-expanded="menuOpen"
        aria-controls="main-nav"
        @click="menuOpen = !menuOpen"
      >
        Menú
      </button>
      <nav id="main-nav" :class="{ open: menuOpen }" aria-label="Principal">
        <RouterLink v-for="link in links" :key="link.to" :to="link.to">{{ link.label }}</RouterLink>
      </nav>
      <div class="company">
        <span class="company-name">{{ myCompany.name }}</span>
        <span v-if="myCompany.verified" class="company-verified">
          <AppIcon name="verified" :size="14" /> Verificado
        </span>
      </div>
    </div>
  </header>
  <main class="container">
    <RouterView />
  </main>
  <footer class="footer">
    <div class="footer-inner">
      <span><span class="status-dot" aria-hidden="true" /> e-CMR electrónico integrado</span>
      <span class="muted">Datos de ejemplo hasta que la API de viajes esté disponible</span>
    </div>
  </footer>
</template>

<style scoped>
.topbar {
  position: sticky;
  top: 0;
  z-index: 10;
  background: var(--color-primary);
  color: #fff;
}
.topbar-inner,
.container,
.footer-inner {
  max-width: var(--container);
  margin: 0 auto;
  padding: 0 16px;
}
.topbar-inner {
  display: flex;
  align-items: center;
  gap: 24px;
  min-height: 64px;
  flex-wrap: wrap;
}
.brand {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  color: #fff;
  font-weight: 700;
  font-size: 16px;
  text-decoration: none;
}
nav {
  display: flex;
  gap: 4px;
  flex: 1;
}
nav a {
  padding: 8px 14px;
  border-radius: var(--radius);
  color: #a9c6d8;
  text-decoration: none;
  font-size: 13px;
  font-weight: 600;
}
nav a:hover {
  color: #fff;
  background: rgb(255 255 255 / 0.08);
}
nav a.router-link-exact-active {
  color: #fff;
  background: var(--color-primary-light);
}
.company {
  display: flex;
  flex-direction: column;
  align-items: flex-end;
  font-size: 12px;
  line-height: 1.3;
}
.company-name {
  font-weight: 600;
}
.company-verified {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  color: #bde9ff;
}
.menu-toggle {
  display: none;
  margin-left: auto;
  border: 1px solid rgb(255 255 255 / 0.3);
  border-radius: var(--radius);
  background: transparent;
  color: #fff;
  font: inherit;
  font-weight: 600;
  padding: 6px 12px;
  cursor: pointer;
}
.container {
  padding-top: 32px;
  padding-bottom: 48px;
}
.footer {
  border-top: 1px solid var(--color-border);
  background: var(--color-surface);
  font-size: 12px;
}
.footer-inner {
  display: flex;
  flex-wrap: wrap;
  justify-content: space-between;
  gap: 8px;
  padding-top: 16px;
  padding-bottom: 16px;
  font-weight: 600;
}
.status-dot {
  display: inline-block;
  width: 8px;
  height: 8px;
  border-radius: 50%;
  background: var(--color-primary-light);
  margin-right: 4px;
}

@media (max-width: 960px) {
  .menu-toggle {
    display: block;
  }
  .company {
    display: none;
  }
  nav {
    display: none;
    flex-basis: 100%;
    flex-direction: column;
    padding-bottom: 12px;
  }
  nav.open {
    display: flex;
  }
}
</style>
