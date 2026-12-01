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
import {
  listVerificationDocuments,
  uploadVerificationDocument,
  verificationDocumentLabel,
  verificationStatusLabel,
  type VerificationDocument,
  type VerificationDocumentType,
} from '@/api/verification'
import PayoutAccountCard from '@/components/PayoutAccountCard.vue'
import { useSessionStore } from '@/stores/session'

// La empresa seleccionada aquí es la empresa activa de toda la web (cabecera).
const session = useSessionStore()

const organizations = ref<Organization[]>([])
const selectedId = ref<string>(session.orgId ?? '')
const vehicles = ref<Vehicle[]>([])
const verificationDocuments = ref<VerificationDocument[]>([])
const error = ref('')
const selectedFile = ref<File | null>(null)
const verificationForm = reactive<{
  docType: VerificationDocumentType
  expiresOn: string
}>({ docType: 'tax_id', expiresOn: '' })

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

const loadVerification = async (id: string) => {
  verificationDocuments.value = session.isCarrier ? await listVerificationDocuments(id) : []
}

const onFileChange = (event: Event) => {
  selectedFile.value = (event.target as HTMLInputElement).files?.[0] ?? null
}

const uploadDocument = () =>
  run(async () => {
    if (!selectedId.value || !selectedFile.value) return
    await uploadVerificationDocument(
      selectedId.value,
      verificationForm.docType,
      selectedFile.value,
      verificationForm.expiresOn,
    )
    verificationDocuments.value = await listVerificationDocuments(selectedId.value)
    selectedFile.value = null
    verificationForm.expiresOn = ''
    const input = document.querySelector<HTMLInputElement>('#verification-file')
    if (input) input.value = ''
    await session.reload()
  })

watch(
  selectedId,
  (id) =>
    run(async () => {
      if (id) session.select(id)
      vehicles.value = id ? await listVehicles(id) : []
      if (id) await loadVerification(id)
      else verificationDocuments.value = []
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

    <section v-if="selectedId && session.isCarrier" class="card verification-card">
      <div class="section-heading">
        <div>
          <p class="eyebrow">Cumplimiento</p>
          <h2>Verificación</h2>
        </div>
        <span class="badge" :class="`badge-${session.org?.verification ?? 'warning'}`">
          {{ verificationStatusLabel[session.org?.verification ?? 'pending'] }}
        </span>
      </div>
      <p class="muted">
        Aporta el CIF/NIF, la tarjeta de transporte y el seguro de mercancías. El operador revisará
        cada documento antes de habilitar la actividad transportista.
      </p>

      <div v-if="verificationDocuments.length" class="document-list">
        <article v-for="document in verificationDocuments" :key="document.id" class="document-row">
          <div>
            <strong>{{ verificationDocumentLabel[document.docType] }}</strong>
            <p class="muted small">{{ document.originalFilename }}</p>
          </div>
          <div class="document-meta">
            <span class="badge" :class="`badge-${document.status}`">
              {{ verificationStatusLabel[document.status] }}
            </span>
            <span v-if="document.expiresOn" class="muted small">
              Caduca el {{ document.expiresOn }}
            </span>
            <span v-if="document.rejectionReason" class="error small">
              {{ document.rejectionReason }}
            </span>
          </div>
        </article>
      </div>
      <p v-else class="muted">Todavía no has aportado documentos.</p>

      <form class="form verification-form" @submit.prevent="uploadDocument">
        <h3>Añadir documento</h3>
        <label class="field"
          >Tipo
          <select v-model="verificationForm.docType">
            <option v-for="(label, type) in verificationDocumentLabel" :key="type" :value="type">
              {{ label }}
            </option>
          </select>
        </label>
        <label class="field"
          >Fecha de caducidad (opcional)
          <input v-model="verificationForm.expiresOn" type="date" />
        </label>
        <label class="field"
          >Archivo
          <input id="verification-file" type="file" required @change="onFileChange" />
        </label>
        <button class="btn btn-primary" type="submit" :disabled="!selectedFile">
          Subir documento
        </button>
      </form>
    </section>

    <PayoutAccountCard
      v-if="selectedId && session.isCarrier"
      :key="selectedId"
      :org-id="selectedId"
    />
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
.verification-card {
  margin-top: 16px;
}
.section-heading {
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
  gap: 16px;
  margin-bottom: 12px;
}
.document-list {
  display: grid;
  gap: 8px;
  margin-top: 16px;
}
.document-row {
  display: flex;
  justify-content: space-between;
  gap: 16px;
  padding: 12px;
  border: 1px solid var(--color-border);
  border-radius: var(--radius);
  background: var(--color-surface-alt);
}
.document-row p {
  margin-top: 2px;
}
.document-meta {
  display: flex;
  flex-wrap: wrap;
  justify-content: flex-end;
  align-items: center;
  gap: 8px;
  text-align: right;
}
.verification-form {
  margin-top: 16px;
  padding-top: 16px;
}
</style>
