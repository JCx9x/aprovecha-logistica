import { createRouter, createWebHistory } from 'vue-router'
import TripView from '../views/TripView.vue'
import { authEnabled, isLoggedIn } from '../auth/oidc'

const router = createRouter({
  history: createWebHistory(import.meta.env.BASE_URL),
  scrollBehavior: () => ({ top: 0 }),
  routes: [
    { path: '/login', name: 'login', component: () => import('../views/LoginView.vue') },
    { path: '/', name: 'trip', component: TripView },
    { path: '/entrega', name: 'delivery', component: () => import('../views/DeliveryView.vue') },
  ],
})

router.beforeEach((to) => {
  if (authEnabled && !isLoggedIn.value && to.name !== 'login') return { name: 'login', query: { next: to.fullPath } }
  if (authEnabled && isLoggedIn.value && to.name === 'login') return { name: 'trip' }
})

export default router
