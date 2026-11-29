import { createRouter, createWebHistory } from 'vue-router'
import TripView from '../views/TripView.vue'

const router = createRouter({
  history: createWebHistory(import.meta.env.BASE_URL),
  routes: [{ path: '/', name: 'trip', component: TripView }],
})

export default router
