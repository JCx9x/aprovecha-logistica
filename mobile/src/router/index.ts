import { createRouter, createWebHistory } from 'vue-router'
import TripView from '../views/TripView.vue'
import { authEnabled, isLoggedIn } from '../auth/oidc'
import { onLegalAcceptanceRequired } from '@web/api/client'
import { useLegalStore } from '@web/stores/legal'

const router = createRouter({
  history: createWebHistory(import.meta.env.BASE_URL),
  scrollBehavior: () => ({ top: 0 }),
  routes: [
    { path: '/login', name: 'login', component: () => import('../views/LoginView.vue') },
    { path: '/', name: 'trip', component: TripView },
    { path: '/entrega', name: 'delivery', component: () => import('../views/DeliveryView.vue') },
    { path: '/condiciones', name: 'legal', component: () => import('../views/LegalView.vue'), meta: { bare: true } },
  ],
})

router.beforeEach(async (to) => {
  if (authEnabled && !isLoggedIn.value && to.name !== 'login') return { name: 'login', query: { next: to.fullPath } }
  if (authEnabled && isLoggedIn.value && to.name === 'login') return { name: 'trip' }
  // Condiciones legales vigentes sin aceptar: primero, aceptarlas (una consulta por sesión)
  if (to.name !== 'login' && to.name !== 'legal' && (await useLegalStore().isPending())) {
    return { name: 'legal', query: { next: to.fullPath } }
  }
})

// Si la API responde 428 (hay una versión nueva de las condiciones), a aceptarla.
onLegalAcceptanceRequired(() => {
  useLegalStore().reset()
  const current = router.currentRoute.value
  if (current.name !== 'legal' && current.name !== 'login') {
    void router.push({ name: 'legal', query: { next: current.fullPath } })
  }
})

export default router
