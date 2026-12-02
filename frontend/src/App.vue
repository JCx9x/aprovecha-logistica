<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import { RouterLink, RouterView, useRoute, useRouter } from 'vue-router'
import AppIcon, { type IconName } from '@/components/AppIcon.vue'
import BrandLogo from '@/components/BrandLogo.vue'
import NotificationBell from '@/components/NotificationBell.vue'
import { getCurrentUser } from '@/api/organizations'
import { useSessionStore } from '@/stores/session'
import { authEnabled, currentUser, isLoggedIn, logout } from '@/auth/oidc'

const session = useSessionStore()
const route = useRoute()
const router = useRouter()
// Login y vuelta del proveedor de identidad: sin navegación ni llamadas a la API.
const isPublic = computed(() => Boolean(route.meta.public))
// Además, la aceptación de las condiciones legales: sin navegación hasta aceptarlas.
const isBare = computed(() => isPublic.value || Boolean(route.meta.bare))
const user = computed(() => (authEnabled && !isPublic.value ? currentUser() : null))
const isOperator = ref(false)
let started = false

// La empresa y el rol se piden al llegar a la primera pantalla con navegación (la API responde
// 428 mientras falten condiciones por aceptar).
function start() {
  if (started || isBare.value || (authEnabled && !isLoggedIn())) return
  started = true
  session.ensureLoaded()
  void getCurrentUser()
    .then((me) => {
      isOperator.value = me.operator
    })
    .catch(() => {
      isOperator.value = false
    })
}
onMounted(async () => {
  await router.isReady()
  start()
  watch(isBare, start)
})

// En móvil la navegación pasa a una barra inferior con icono y etiqueta corta
// (maquetas móviles de docs/diseno/movil/).
const links: { to: string; label: string; short: string; icon: IconName }[] = [
  { to: '/', label: 'Inicio', short: 'Inicio', icon: 'grid' },
  { to: '/mapa', label: 'Mapa', short: 'Mapa', icon: 'map' },
  { to: '/viajes', label: 'Mis viajes', short: 'Viajes', icon: 'truck' },
  { to: '/envios', label: 'Mis envíos', short: 'Envíos', icon: 'package' },
  { to: '/empresas', label: 'Empresas y vehículos', short: 'Empresa', icon: 'building' },
]
</script>

<template>
  <header class="topbar">
    <div class="topbar-inner">
      <RouterLink to="/" class="brand">
        <BrandLogo :size="36" />
      </RouterLink>
      <nav v-if="!isBare" class="main-nav" aria-label="Principal">
        <RouterLink v-for="link in links" :key="link.to" :to="link.to">
          <AppIcon class="nav-icon" :name="link.icon" :size="22" />
          <span class="nav-label">{{ link.label }}</span>
          <span class="nav-short">{{ link.short }}</span>
        </RouterLink>
        <RouterLink v-if="isOperator" to="/operador/backoffice">
          <AppIcon class="nav-icon" name="map" :size="22" />
          <span class="nav-label">Backoffice</span>
          <span class="nav-short">Operador</span>
        </RouterLink>
        <RouterLink v-if="isOperator" to="/operador/incidencias">
          <AppIcon class="nav-icon" name="alert" :size="22" />
          <span class="nav-label">Incidencias</span>
          <span class="nav-short">Incid.</span>
        </RouterLink>
      </nav>
      <NotificationBell v-if="!isBare && (!authEnabled || isLoggedIn())" />
      <div v-if="!isBare" class="company">
        <select
          v-if="session.organizations.length > 1"
          class="company-select"
          aria-label="Empresa con la que trabajas"
          :value="session.orgId ?? ''"
          @change="session.select(($event.target as HTMLSelectElement).value)"
        >
          <option v-for="o in session.organizations" :key="o.id" :value="o.id">
            {{ o.legalName }}
          </option>
        </select>
        <span v-else-if="session.org" class="company-name">{{ session.org.legalName }}</span>
        <RouterLink v-else to="/empresas" class="company-name">Da de alta tu empresa</RouterLink>
        <span v-if="session.org?.verification === 'verified'" class="company-verified">
          <AppIcon name="verified" :size="14" /> Verificado
        </span>
        <button
          v-if="user"
          type="button"
          class="logout"
          :title="user.email ?? undefined"
          @click="logout()"
        >
          Cerrar sesión
        </button>
      </div>
    </div>
  </header>
  <main class="container">
    <p v-if="!authEnabled" class="auth-notice" role="status">
      Modo local: el inicio de sesión está desactivado. No uses este entorno con datos reales.
    </p>
    <RouterView />
  </main>
  <footer class="footer">
    <div class="footer-inner">
      <span><span class="status-dot" aria-hidden="true" /> e-CMR electrónico integrado</span>
      <RouterLink v-if="!isBare" to="/condiciones" class="legal-link"
        >Condiciones legales</RouterLink
      >
      <span v-if="session.error" class="muted">Sin conexión con la API: {{ session.error }}</span>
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
.auth-notice {
  margin: 16px 0 0;
  padding: 10px 14px;
  border: 1px solid var(--color-accent);
  border-radius: var(--radius);
  background: #fff7ed;
  color: #9a3412;
  font-size: 13px;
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
.logout {
  margin-top: 2px;
  padding: 0;
  border: 0;
  background: none;
  color: #a9c6d8;
  font: inherit;
  cursor: pointer;
  text-decoration: underline;
}
.logout:hover {
  color: #fff;
}
.company-name {
  font-weight: 600;
  color: #fff;
}
.company-select {
  max-width: 220px;
  padding: 4px 8px;
  border: 1px solid rgb(255 255 255 / 0.3);
  border-radius: var(--radius);
  background: var(--color-primary-light);
  color: #fff;
  font: inherit;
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
.legal-link {
  color: var(--color-text-muted);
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
  .company-name,
  .company-select {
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
