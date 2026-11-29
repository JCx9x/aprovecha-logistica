import { createRouter, createWebHistory } from 'vue-router'
import HomeView from '../views/HomeView.vue'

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
  ],
})

export default router
