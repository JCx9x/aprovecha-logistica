import { createRouter, createWebHistory } from 'vue-router'
import TripView from '../views/TripView.vue'

const router = createRouter({
  history: createWebHistory(import.meta.env.BASE_URL),
  scrollBehavior: () => ({ top: 0 }),
  routes: [
    { path: '/', name: 'trip', component: TripView },
    { path: '/entrega', name: 'delivery', component: () => import('../views/DeliveryView.vue') },
  ],
})

export default router
