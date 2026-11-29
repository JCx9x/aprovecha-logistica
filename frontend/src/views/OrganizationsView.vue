<script setup lang="ts">
import { onMounted, reactive, ref, watch } from 'vue'
import {
  createOrganization,
  listOrganizations,
  orgKindLabel,
  type CreateOrganization,
  type Organization,
} from '@/api/organizations'
import { createVehicle, listVehicles, type CreateVehicle, type Vehicle } from '@/api/vehicles'
import { useSessionStore } from '@/stores/session'

// La empresa seleccionada aquí es la empresa activa de toda la web (cabecera).
const session = useSessionStore()

const organizations = ref<Organization[]>([])
const selectedId = ref<string>(session.orgId ?? '')
const vehicles = ref<Vehicle[]>([])
const error = ref('')

const newOrg = reactive<CreateOrganization>({ kind: 'carrier', legalName: '', taxId: '' })
const newVehicle = reactive<CreateVehicle>({ plate: '', payloadKg: 24000, volumeM3: 90 })

async function run(action: () => Promise<void>) {
  error.value = ''
  try {
    await action()
  } catch (e) {
    error.value = e instanceof Error ? e.message : String(e)
  }
}

const loadOrganizations = () =>
  run(async () => {
    organizations.value = await listOrganizations()
    await session.ensureLoaded()
    selectedId.value = session.orgId ?? ''
  })

const addOrganization = () =>
  run(async () => {
    const org = await createOrganization({ ...newOrg })
    organizations.value.push(org)
    await session.reload()
    selectedId.value = org.id
    newOrg.legalName = ''
    newOrg.taxId = ''
  })

const addVehicle = () =>
  run(async () => {
    vehicles.value.push(await createVehicle(selectedId.value, { ...newVehicle }))
    newVehicle.plate = ''
  })

watch(
  selectedId,
  (id) =>
    run(async () => {
      if (id) session.select(id)
      vehicles.value = id ? await listVehicles(id) : []
    }),
  { immediate: true },
)

onMounted(loadOrganizations)
</script>

<template>
  <h1>Empresas y vehículos</h1>
  <p v-if="error" class="error" role="alert">{{ error }}</p>

  <div class="grid">
    <section class="card">
      <h2>Empresas</h2>
      <ul class="list">
        <li v-for="org in organizations" :key="org.id">
          <label>
            <input v-model="selectedId" type="radio" name="org" :value="org.id" />
            <strong>{{ org.legalName }}</strong>
            <span class="muted"> · {{ orgKindLabel[org.kind] }} · {{ org.taxId }}</span>
          </label>
        </li>
        <li v-if="organizations.length === 0" class="muted">Todavía no hay empresas.</li>
      </ul>

      <form class="form" @submit.prevent="addOrganization">
        <h3>Nueva empresa</h3>
        <label class="field"
          >Tipo
          <select v-model="newOrg.kind">
            <option v-for="(label, kind) in orgKindLabel" :key="kind" :value="kind">
              {{ label }}
            </option>
          </select>
        </label>
        <label class="field">Razón social <input v-model="newOrg.legalName" required /></label>
        <label class="field">CIF/NIF <input v-model="newOrg.taxId" required /></label>
        <button class="btn btn-primary" type="submit">Crear empresa</button>
      </form>
    </section>

    <section class="card">
      <h2>Vehículos</h2>
      <p v-if="!selectedId" class="muted">Selecciona una empresa para ver sus vehículos.</p>
      <template v-else>
        <table v-if="vehicles.length" class="table">
          <thead>
            <tr>
              <th>Matrícula</th>
              <th>Carga útil</th>
              <th>Palés</th>
              <th>Volumen</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="v in vehicles" :key="v.id">
              <td>{{ v.plate }}</td>
              <td>{{ v.payloadKg.toLocaleString('es-ES') }} kg</td>
              <td>{{ v.palletPositions }}</td>
              <td>{{ v.volumeM3 }} m³</td>
            </tr>
          </tbody>
        </table>
        <p v-else class="muted">Esta empresa no tiene vehículos.</p>

        <form class="form" @submit.prevent="addVehicle">
          <h3>Nuevo tráiler de lona</h3>
          <label class="field">Matrícula <input v-model="newVehicle.plate" required /></label>
          <label class="field"
            >Carga útil (kg)
            <input v-model.number="newVehicle.payloadKg" type="number" min="1" required />
          </label>
          <label class="field"
            >Volumen (m³)
            <input
              v-model.number="newVehicle.volumeM3"
              type="number"
              min="0.01"
              step="0.01"
              required
            />
          </label>
          <button class="btn btn-primary" type="submit">Añadir vehículo</button>
        </form>
      </template>
    </section>
  </div>
</template>

<style scoped>
.grid {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(320px, 1fr));
  gap: 16px;
}
.list {
  list-style: none;
  padding: 0;
  display: grid;
  gap: 8px;
}
.form {
  display: grid;
  gap: 12px;
  margin-top: 16px;
  border-top: 1px solid var(--color-border);
}
.table {
  width: 100%;
  border-collapse: collapse;
}
.table th,
.table td {
  text-align: left;
  padding: 6px 4px;
  border-bottom: 1px solid var(--color-border);
}
</style>
