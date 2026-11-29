import { createRouter, createWebHistory } from 'vue-router'
import HomeView from '../views/HomeView.vue'

const router = createRouter({
  history: createWebHistory(import.meta.env.BASE_URL),
  routes: [
    { path: '/', name: 'home', component: HomeView },
    {
      path: '/empresas',
      name: 'organizations',
      component: () => import('../views/OrganizationsView.vue'),
    },
  ],
})

export default router
