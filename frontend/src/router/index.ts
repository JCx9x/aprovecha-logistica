import { createRouter, createWebHistory } from 'vue-router'
import HomeView from '../views/HomeView.vue'
import { authEnabled, isLoggedIn } from '../auth/oidc'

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

// Con el login activo, todas las pantallas salvo las públicas exigen sesión.
router.beforeEach((to) => {
  if (authEnabled && !to.meta.public && !isLoggedIn()) {
    return { name: 'login', query: { redirect: to.fullPath } }
  }
})

export default router
