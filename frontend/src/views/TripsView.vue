<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { RouterLink } from 'vue-router'
import AppIcon from '@/components/AppIcon.vue'
import { useTrip } from '@/composables/useTrip'
import { listMembers, type Member } from '@/api/organizations'
import { tripStatusLabel } from '@/api/trips'
import { useSessionStore } from '@/stores/session'
import { formatKm } from '@/utils/format'
import { formatDateTime } from '@/utils/trip'

const session = useSessionStore()
const { trips, loading, error } = useTrip()

const members = ref<Member[]>([])
watch(
  () => session.orgId,
  async (orgId) => {
    members.value = orgId ? await listMembers(orgId).catch(() => []) : []
  },
  { immediate: true },
)
const names = computed(() => new Map(members.value.map((m) => [m.userId, m.fullName])))
const driverName = (id: string | null) => (id ? (names.value.get(id) ?? 'Asignado') : null)
</script>

<template>
  <div class="page-head">
    <div>
      <h1>Mis viajes</h1>
      <p class="muted">Viajes de {{ session.org?.legalName ?? 'tu empresa' }} con su estado.</p>
    </div>
    <RouterLink to="/viajes/nuevo" class="btn btn-primary">
      <AppIcon name="plus" :size="16" /> Publicar viaje
    </RouterLink>
  </div>

  <p v-if="error" class="error" role="alert">{{ error }}</p>
  <p v-else-if="loading" class="muted">Cargando…</p>
  <p v-else-if="!session.isCarrier" class="card muted">
    Solo las empresas transportistas publican viajes. Cambia de empresa o da de alta una en
    <RouterLink to="/empresas">Empresas y vehículos</RouterLink>.
  </p>
  <p v-else-if="trips.length === 0" class="card muted">Todavía no has publicado ningún viaje.</p>
  <section v-else class="card flush">
    <div class="table-wrap">
      <table class="table">
        <thead>
          <tr>
            <th>Ruta</th>
            <th>Salida</th>
            <th>Conductor</th>
            <th>Paradas</th>
            <th class="num">Distancia</th>
            <th>Estado</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="t in trips" :key="t.id">
            <td>
              <RouterLink :to="`/viajes/${t.id}`" class="strong">
                {{ t.originAddress }} → {{ t.destinationAddress }}
              </RouterLink>
            </td>
            <td>{{ formatDateTime(t.departureAt) }}</td>
            <td>
              <span v-if="t.driverId">{{ driverName(t.driverId) }}</span>
              <span v-else class="muted">Sin asignar</span>
            </td>
            <td>{{ t.stopCount }}</td>
            <td class="num">{{ t.routeLengthM != null ? formatKm(t.routeLengthM) : '-' }}</td>
            <td>
              <span class="badge" :class="{ 'badge-info': t.status === 'in_progress' }">{{
                tripStatusLabel[t.status]
              }}</span>
            </td>
          </tr>
        </tbody>
      </table>
    </div>
  </section>
</template>

<style scoped>
.flush {
  padding: 0;
  overflow: hidden;
}
.table-wrap {
  overflow-x: auto;
}
.num {
  text-align: right;
}
</style>
