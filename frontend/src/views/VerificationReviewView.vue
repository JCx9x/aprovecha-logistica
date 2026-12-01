<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import AppIcon from '@/components/AppIcon.vue'
import OperatorNav from '@/components/OperatorNav.vue'
import {
  approveVerificationDocument,
  listPendingVerificationDocuments,
  rejectVerificationDocument,
  verificationDocumentLabel,
  verificationStatusLabel,
  type OperatorVerificationDocument,
} from '@/api/verification'

const documents = ref<OperatorVerificationDocument[]>([])
const error = ref('')
const loading = ref(true)
const reasonById = reactive<Record<string, string>>({})

async function load() {
  loading.value = true
  error.value = ''
  try {
    documents.value = await listPendingVerificationDocuments()
  } catch (e) {
    error.value = e instanceof Error ? e.message : String(e)
  } finally {
    loading.value = false
  }
}

async function approve(id: string) {
  error.value = ''
  try {
    await approveVerificationDocument(id)
    await load()
  } catch (e) {
    error.value = e instanceof Error ? e.message : String(e)
  }
}

async function reject(document: OperatorVerificationDocument) {
  const reason = reasonById[document.id]?.trim()
  if (!reason) {
    error.value = 'Escribe el motivo del rechazo antes de continuar.'
    return
  }
  error.value = ''
  try {
    await rejectVerificationDocument(document.id, reason)
    delete reasonById[document.id]
    await load()
  } catch (e) {
    error.value = e instanceof Error ? e.message : String(e)
  }
}

function formatDate(value: string | null) {
  return value ? new Intl.DateTimeFormat('es-ES').format(new Date(value)) : 'Sin caducidad indicada'
}

onMounted(load)
</script>

<template>
  <div class="page-head">
    <div>
      <p class="eyebrow">Backoffice</p>
      <h1>Revisión de empresas</h1>
      <p class="muted">Documentos pendientes de empresas transportistas.</p>
    </div>
    <button class="btn" type="button" :disabled="loading" @click="load">Actualizar</button>
  </div>
  <OperatorNav />

  <p v-if="error" class="error" role="alert">{{ error }}</p>
  <div v-if="loading" class="card muted">Cargando documentos pendientes…</div>
  <div v-else-if="documents.length === 0" class="card empty-state">
    <AppIcon name="check-circle" :size="32" />
    <h2>Todo revisado</h2>
    <p class="muted">No hay documentos pendientes en este momento.</p>
  </div>
  <div v-else class="review-list">
    <article v-for="document in documents" :key="document.id" class="card review-card">
      <div class="review-heading">
        <div>
          <p class="eyebrow">{{ verificationDocumentLabel[document.docType] }}</p>
          <h2>{{ document.legalName }}</h2>
          <p class="muted">CIF/NIF {{ document.taxId }} · {{ document.originalFilename }}</p>
        </div>
        <span class="badge badge-warning">{{ verificationStatusLabel[document.status] }}</span>
      </div>
      <dl class="document-details">
        <div>
          <dt>Tipo MIME</dt>
          <dd>{{ document.contentType }}</dd>
        </div>
        <div>
          <dt>Tamaño</dt>
          <dd>{{ document.sizeBytes.toLocaleString('es-ES') }} bytes</dd>
        </div>
        <div>
          <dt>Caducidad</dt>
          <dd>{{ formatDate(document.expiresOn) }}</dd>
        </div>
      </dl>
      <div class="review-actions">
        <button class="btn btn-secondary" type="button" @click="approve(document.id)">
          Aprobar documento
        </button>
        <div class="reject-action">
          <label class="field"
            >Motivo del rechazo
            <input v-model="reasonById[document.id]" placeholder="Qué debe corregir la empresa" />
          </label>
          <button class="btn btn-danger-soft" type="button" @click="reject(document)">
            Rechazar
          </button>
        </div>
      </div>
    </article>
  </div>
</template>

<style scoped>
.review-list {
  display: grid;
  gap: 16px;
}
.review-card {
  display: grid;
  gap: 16px;
}
.review-heading {
  display: flex;
  justify-content: space-between;
  gap: 16px;
  align-items: flex-start;
}
.document-details {
  display: flex;
  flex-wrap: wrap;
  gap: 24px;
  margin: 0;
  padding: 12px;
  background: var(--color-surface-alt);
  border-radius: var(--radius);
}
.document-details div {
  min-width: 160px;
}
.document-details dt {
  color: var(--color-text-muted);
  font-size: 12px;
}
.document-details dd {
  margin: 2px 0 0;
  font-weight: 600;
}
.review-actions {
  display: flex;
  align-items: flex-end;
  justify-content: space-between;
  gap: 16px;
}
.reject-action {
  display: flex;
  align-items: flex-end;
  gap: 8px;
  flex: 1;
  max-width: 560px;
}
.reject-action .field {
  flex: 1;
}
.empty-state {
  display: grid;
  justify-items: center;
  gap: 8px;
  padding: 48px 24px;
  text-align: center;
  color: var(--color-free-text);
}
@media (max-width: 700px) {
  .review-actions,
  .reject-action {
    align-items: stretch;
    flex-direction: column;
  }
  .reject-action {
    max-width: none;
  }
  .review-heading {
    flex-direction: column;
  }
}
</style>
