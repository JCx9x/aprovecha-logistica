import { createRouter, createWebHistory } from 'vue-router'
import HomeView from '../views/HomeView.vue'
import { authEnabled, isLoggedIn } from '../auth/oidc'
import { onLegalAcceptanceRequired } from '../api/client'
import { useLegalStore } from '../stores/legal'

const router = createRouter({
  history: createWebHistory(import.meta.env.BASE_URL),
  scrollBehavior: () => ({ top: 0 }),
  routes: [
    { path: '/', name: 'home', component: HomeView },
    { path: '/mapa', name: 'map', component: () => import('../views/OpportunityMapView.vue') },
    { path: '/viajes', name: 'trips', component: () => import('../views/TripsView.vue') },
    {
      path: '/viajes/nuevo',
      name: 'publish-trip',
      component: () => import('../views/PublishTripView.vue'),
    },
    {
      path: '/viajes/:id',
      name: 'trip',
      component: () => import('../views/TripDetailView.vue'),
      props: true,
    },
    { path: '/envios', name: 'shipments', component: () => import('../views/ShipmentsView.vue') },
    {
      path: '/envios/nuevo',
      name: 'publish-shipment',
      component: () => import('../views/PublishShipmentView.vue'),
    },
    {
      path: '/coincidencias/:id',
      name: 'match',
      component: () => import('../views/MatchView.vue'),
      props: true,
    },
    {
      path: '/operaciones/:id',
      name: 'operation',
      component: () => import('../views/OperationView.vue'),
      props: true,
    },
    {
      path: '/empresas',
      name: 'organizations',
      component: () => import('../views/OrganizationsView.vue'),
    },
    {
      path: '/operador/backoffice',
      name: 'backoffice',
      component: () => import('../views/BackofficeView.vue'),
    },
    {
      path: '/operador/metricas',
      name: 'pilot-metrics',
      component: () => import('../views/PilotMetricsView.vue'),
    },
    {
      path: '/operador/verificacion',
      name: 'verification-review',
      component: () => import('../views/VerificationReviewView.vue'),
    },
    {
      path: '/operador/ajustes',
      name: 'platform-settings',
      component: () => import('../views/PlatformSettingsView.vue'),
    },
    {
      path: '/operador/condiciones',
      name: 'legal-documents',
      component: () => import('../views/LegalDocumentsView.vue'),
    },
    {
      path: '/condiciones',
      name: 'legal',
      component: () => import('../views/LegalAcceptanceView.vue'),
      meta: { bare: true },
    },
    {
      path: '/operador/incidencias',
      name: 'incident-review',
      component: () => import('../views/IncidentReviewView.vue'),
    },
    {
      path: '/entrar',
      name: 'login',
      component: () => import('../views/LoginView.vue'),
      meta: { public: true },
    },
    {
      path: '/auth/callback',
      name: 'auth-callback',
      component: () => import('../views/AuthCallbackView.vue'),
      meta: { public: true },
    },
  ],
})

// Con el login activo, todas las pantallas salvo las públicas exigen sesión. Después, quien tenga
// condiciones legales vigentes sin aceptar va a /condiciones (una consulta por sesión).
router.beforeEach(async (to) => {
  if (to.meta.public) return
  if (authEnabled && !isLoggedIn()) {
    return { name: 'login', query: { redirect: to.fullPath } }
  }
  if (to.name !== 'legal' && (await useLegalStore().isPending())) {
    return { name: 'legal', query: { redirect: to.fullPath } }
  }
})

// Si la API responde 428 (p. ej. el operador acaba de publicar otra versión), a aceptarla.
onLegalAcceptanceRequired(() => {
  useLegalStore().reset()
  const current = router.currentRoute.value
  if (current.name !== 'legal' && !current.meta.public) {
    void router.push({ name: 'legal', query: { redirect: current.fullPath } })
  }
})

export default router
