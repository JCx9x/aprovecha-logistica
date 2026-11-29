<script setup lang="ts">
import { RouterLink, RouterView } from 'vue-router'
import AppIcon, { type IconName } from '@/components/AppIcon.vue'
import { myCompany } from '@/demo/data'

// En móvil la navegación pasa a una barra inferior con icono y etiqueta corta
// (maquetas móviles de docs/diseno/movil/).
const links: { to: string; label: string; short: string; icon: IconName }[] = [
  { to: '/', label: 'Inicio', short: 'Inicio', icon: 'grid' },
  { to: '/mapa', label: 'Mapa', short: 'Mapa', icon: 'map' },
  { to: '/viajes/demo', label: 'Mis viajes', short: 'Viajes', icon: 'truck' },
  { to: '/operaciones/demo', label: 'Mis envíos', short: 'Envíos', icon: 'package' },
  { to: '/empresas', label: 'Empresas y vehículos', short: 'Empresa', icon: 'building' },
]
</script>

<template>
  <header class="topbar">
    <div class="topbar-inner">
      <RouterLink to="/" class="brand">
        <span class="brand-icon"><AppIcon name="truck" :size="20" /></span>
        <!-- TODO: nombre y logotipo pendientes (docs/producto/decisiones-abiertas.md) -->
        [Nombre]
      </RouterLink>
      <nav class="main-nav" aria-label="Principal">
        <RouterLink v-for="link in links" :key="link.to" :to="link.to">
          <AppIcon class="nav-icon" :name="link.icon" :size="22" />
          <span class="nav-label">{{ link.label }}</span>
          <span class="nav-short">{{ link.short }}</span>
        </RouterLink>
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
.brand-icon {
  display: inline-grid;
  place-items: center;
}
.main-nav {
  display: flex;
  gap: 4px;
  flex: 1;
}
.main-nav a {
  padding: 8px 14px;
  border-radius: var(--radius);
  color: #a9c6d8;
  text-decoration: none;
  font-size: 13px;
  font-weight: 600;
}
.main-nav a:hover {
  color: #fff;
  background: rgb(255 255 255 / 0.08);
}
.main-nav a.router-link-exact-active {
  color: #fff;
  background: var(--color-primary-light);
}
.nav-icon,
.nav-short {
  display: none;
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
  .main-nav a {
    padding: 8px 10px;
  }
}

/* Móvil: cabecera compacta y navegación en barra inferior fija. */
@media (max-width: 768px) {
  .topbar-inner {
    min-height: 56px;
    justify-content: space-between;
  }
  .brand-icon {
    width: 36px;
    height: 36px;
    border-radius: var(--radius);
    background: var(--color-primary-light);
  }
  .company-name {
    max-width: 160px;
    overflow: hidden;
    text-overflow: ellipsis;
    white-space: nowrap;
  }
  .main-nav {
    position: fixed;
    inset: auto 0 0;
    z-index: 20;
    gap: 0;
    padding: 6px 4px calc(6px + env(safe-area-inset-bottom));
    border-top: 1px solid var(--color-border);
    background: var(--color-surface);
  }
  .main-nav a {
    flex: 1;
    display: grid;
    justify-items: center;
    gap: 2px;
    padding: 6px 2px;
    color: var(--color-text-muted);
    font-size: 11px;
  }
  .main-nav a:hover {
    color: var(--color-primary);
    background: transparent;
  }
  .main-nav a.router-link-exact-active {
    color: var(--color-primary-light);
    background: transparent;
  }
  .nav-icon,
  .nav-short {
    display: block;
  }
  .nav-label {
    display: none;
  }
  .container {
    padding-top: 16px;
  }
  /* Deja sitio a la barra inferior. */
  .footer {
    padding-bottom: calc(72px + env(safe-area-inset-bottom));
  }
}
</style>
