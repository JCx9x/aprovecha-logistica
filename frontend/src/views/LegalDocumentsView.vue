<script setup lang="ts">
/**
 * Condiciones legales para el operador (/operador/condiciones): versión vigente de cada documento,
 * cuántas personas la han aceptado e historial, y «Publicar versión», que la hace vigente al
 * momento y obliga a todos a aceptarla otra vez. El texto lo da la validación legal; aquí se pega
 * sin tocar el código.
 */
import { computed, onMounted, reactive, ref } from 'vue'
import OperatorNav from '@/components/OperatorNav.vue'
import {
  legalKindLabels,
  listLegalDocuments,
  publishLegalDocument,
  type LegalDocumentKind,
  type PublishedLegalDocument,
} from '@/api/legal'
import { formatDateTime } from '@/utils/trip'

const documents = ref<PublishedLegalDocument[]>([])
const loading = ref(true)
const error = ref('')
const published = ref('')
const sending = ref(false)
const confirming = ref(false)
const form = reactive({ kind: 'terms' as LegalDocumentKind, version: '', title: '', body: '' })

const current = computed(() => documents.value.filter((d) => d.current))
const canPublish = computed(
  () => form.version.trim() !== '' && form.title.trim() !== '' && form.body.trim() !== '',
)

async function load() {
  error.value = ''
  try {
    documents.value = await listLegalDocuments()
  } catch (e) {
    error.value = e instanceof Error ? e.message : String(e)
  } finally {
    loading.value = false
  }
}
onMounted(load)

/** Parte del texto vigente de ese tipo, para cambiar solo lo que haga falta. */
function startFrom(kind: LegalDocumentKind) {
  const doc = current.value.find((d) => d.kind === kind)
  form.kind = kind
  form.title = doc?.title ?? legalKindLabels[kind]
  form.body = doc?.body ?? ''
  form.version = ''
  confirming.value = false
}

async function publish() {
  if (!confirming.value) {
    confirming.value = true
    return
  }
  error.value = ''
  published.value = ''
  sending.value = true
  try {
    const doc = await publishLegalDocument({ ...form })
    published.value = `Publicada la versión ${doc.version} de ${legalKindLabels[doc.kind]}.`
    form.version = ''
    form.title = ''
    form.body = ''
    await load()
  } catch (e) {
    error.value = e instanceof Error ? e.message : String(e)
  } finally {
    sending.value = false
    confirming.value = false
  }
}
</script>

<template>
  <div class="page-head">
    <div>
      <p class="eyebrow">Backoffice</p>
      <h1>Condiciones legales</h1>
    </div>
  </div>
  <OperatorNav />
  <p v-if="loading" class="card muted">Cargando condiciones…</p>
  <template v-else>
    <section class="card">
      <h2>Versiones vigentes</h2>
      <table class="table">
        <thead>
          <tr>
            <th>Documento</th>
            <th>Versión</th>
            <th>Publicada</th>
            <th class="num">Aceptaciones</th>
            <th></th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="d in current" :key="d.id">
            <td>{{ legalKindLabels[d.kind] }}</td>
            <td>{{ d.version }}</td>
            <td>{{ formatDateTime(d.publishedAt) }}</td>
            <td class="num">{{ d.acceptances }}</td>
            <td>
              <button type="button" class="btn-link" @click="startFrom(d.kind)">
                Nueva versión
              </button>
            </td>
          </tr>
        </tbody>
      </table>
    </section>

    <section class="card publish">
      <h2>Publicar una versión</h2>
      <p class="muted small">
        Se aplica al momento: todas las personas tendrán que aceptarla antes de seguir usando
        JunCan. Las versiones publicadas no se editan; para corregir, publica otra.
      </p>
      <div class="row">
        <label class="field">
          <span>Documento</span>
          <select v-model="form.kind">
            <option v-for="(label, kind) in legalKindLabels" :key="kind" :value="kind">
              {{ label }}
            </option>
          </select>
        </label>
        <label class="field">
          <span>Versión</span>
          <input v-model="form.version" maxlength="60" placeholder="p. ej. 2027-01" />
        </label>
      </div>
      <label class="field">
        <span>Título</span>
        <input v-model="form.title" maxlength="200" />
      </label>
      <label class="field">
        <span>Texto (separa los párrafos con una línea en blanco)</span>
        <textarea v-model="form.body" rows="12" />
      </label>
      <p v-if="error" class="error" role="alert">{{ error }}</p>
      <p v-else-if="published" class="success" role="status">{{ published }}</p>
      <div class="actions">
        <button
          type="button"
          class="btn btn-primary"
          :disabled="!canPublish || sending"
          @click="publish"
        >
          {{ confirming ? 'Confirmar: pedir a todos que la acepten' : 'Publicar versión' }}
        </button>
      </div>
    </section>

    <section class="card">
      <h2>Historial</h2>
      <table class="table">
        <thead>
          <tr>
            <th>Documento</th>
            <th>Versión</th>
            <th>Publicada</th>
            <th class="num">Aceptaciones</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="d in documents" :key="d.id">
            <td>
              {{ legalKindLabels[d.kind] }}
              <span v-if="d.current" class="badge badge-info">Vigente</span>
            </td>
            <td>{{ d.version }}</td>
            <td>{{ formatDateTime(d.publishedAt) }}</td>
            <td class="num">{{ d.acceptances }}</td>
          </tr>
        </tbody>
      </table>
    </section>
  </template>
</template>

<style scoped>
.card {
  margin-bottom: 16px;
}
.card h2 {
  margin: 0 0 12px;
  font-size: 18px;
}
.publish {
  display: grid;
  gap: 12px;
}
.row {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(220px, 1fr));
  gap: 12px;
}
.actions {
  display: flex;
  justify-content: flex-end;
}
.success {
  color: var(--color-primary);
}
.table {
  width: 100%;
}
@media (max-width: 768px) {
  .table {
    display: block;
    overflow-x: auto;
  }
}
</style>
