<script setup lang="ts">
import { onMounted, ref } from 'vue'
import CapacityBar from '@/components/CapacityBar.vue'

const apiStatus = ref<'cargando' | 'UP' | 'sin conexión'>('cargando')

onMounted(async () => {
  try {
    const res = await fetch('/actuator/health')
    apiStatus.value = res.ok ? 'UP' : 'sin conexión'
  } catch {
    apiStatus.value = 'sin conexión'
  }
})

// Datos de ejemplo hasta que exista el módulo de viajes.
const demoLegs = [
  { label: 'Albacete → Córdoba', free: 12, total: 33 },
  { label: 'Córdoba → Sevilla', free: 8, total: 33 },
  { label: 'Sevilla → Cádiz', free: 12, total: 33 },
]
</script>

<template>
  <section class="actions">
    <article class="card action">
      <h2>Voy a realizar un viaje</h2>
      <p class="muted">Publica tu ruta y vende el espacio libre de tu camión por tramos.</p>
      <button class="btn btn-primary" disabled title="Próximamente">Publicar viaje</button>
    </article>
    <article class="card action">
      <h2>Necesito transportar</h2>
      <p class="muted">Publica tu mercancía paletizada y encuentra viajes compatibles.</p>
      <button class="btn" disabled title="Próximamente">Publicar mercancía</button>
    </article>
  </section>

  <section class="card">
    <h3>Mi viaje activo <span class="muted demo">(ejemplo)</span></h3>
    <CapacityBar v-for="leg in demoLegs" :key="leg.label" v-bind="leg" class="leg" />
  </section>

  <p class="muted status">
    Estado de la API: <strong>{{ apiStatus }}</strong>
  </p>
</template>

<style scoped>
.actions {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(280px, 1fr));
  gap: 16px;
  margin-bottom: 16px;
}
.action h2 {
  margin-top: 0;
}
.leg + .leg {
  margin-top: 12px;
}
.demo {
  font-size: 0.85rem;
  font-weight: 400;
}
.status {
  font-size: 0.85rem;
}
</style>
