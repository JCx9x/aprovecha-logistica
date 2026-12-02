<script setup lang="ts">
/**
 * Aceptación expresa de las condiciones legales vigentes: cada documento pendiente con su texto,
 * su versión y una casilla propia; «Aceptar y continuar» solo se activa con todas marcadas. Si no
 * queda nada pendiente, muestra los documentos aceptados y cuándo (para volver a leerlos).
 *
 * Lo usan la web (/condiciones) y la app del conductor: solo imports relativos.
 */
import { computed, onMounted, reactive, ref } from 'vue'
import { useLegalStore } from '../stores/legal'
import { legalKindLabels, type CurrentLegalDocument } from '../api/legal'
import { formatDateTime } from '../utils/trip'

const article: Record<string, string> = { terms: 'las', privacy: 'la' }

const emit = defineEmits<{ accepted: [] }>()

const legal = useLegalStore()
const loading = ref(true)
const sending = ref(false)
const error = ref('')
const checked = reactive<Record<string, boolean>>({})

const documents = computed(() => legal.status?.documents ?? [])
const pendingDocs = computed(() => documents.value.filter((d) => !d.acceptedAt))
const allChecked = computed(() => pendingDocs.value.every((d) => checked[d.id]))
const shown = computed(() => (pendingDocs.value.length ? pendingDocs.value : documents.value))

function paragraphs(doc: CurrentLegalDocument) {
  return doc.body
    .split(/\n\s*\n/)
    .map((p) => p.trim())
    .filter(Boolean)
}

onMounted(async () => {
  legal.reset()
  const status = await legal.ensureLoaded()
  if (!status) error.value = 'No se han podido cargar las condiciones. Inténtalo de nuevo.'
  loading.value = false
})

async function accept() {
  error.value = ''
  sending.value = true
  try {
    const status = await legal.accept(pendingDocs.value.map((d) => d.id))
    if (!status.pending) emit('accepted')
  } catch (e) {
    // 422: el operador acaba de publicar otra versión; se vuelven a cargar para leerla
    error.value = e instanceof Error ? e.message : String(e)
    legal.reset()
    await legal.ensureLoaded()
  } finally {
    sending.value = false
  }
}
</script>

<template>
  <div class="legal">
    <p v-if="loading" class="card muted">Cargando condiciones…</p>
    <template v-else>
      <p v-if="pendingDocs.length" class="intro">
        Para usar JunCan tienes que leer y aceptar
        {{ pendingDocs.length === 1 ? 'este documento' : 'estos documentos' }}. Si cambian, te lo
        pediremos otra vez.
      </p>
      <article v-for="doc in shown" :key="doc.id" class="card legal-doc">
        <header class="doc-head">
          <h2>{{ doc.title }}</h2>
          <span class="badge badge-info">Versión {{ doc.version }}</span>
        </header>
        <div class="doc-body" tabindex="0" :aria-label="doc.title">
          <p v-for="(p, i) in paragraphs(doc)" :key="i">{{ p }}</p>
        </div>
        <label v-if="!doc.acceptedAt" class="check">
          <input v-model="checked[doc.id]" type="checkbox" />
          <span>
            He leído y acepto {{ article[doc.kind] ?? '' }}
            <strong>{{ legalKindLabels[doc.kind] ?? doc.title }}</strong> (versión
            {{ doc.version }}).
          </span>
        </label>
        <p v-else class="muted small accepted">Aceptada el {{ formatDateTime(doc.acceptedAt) }}.</p>
      </article>
      <p v-if="error" class="error" role="alert">{{ error }}</p>
      <button
        v-if="pendingDocs.length"
        type="button"
        class="btn btn-primary btn-block"
        :disabled="!allChecked || sending"
        @click="accept"
      >
        {{ sending ? 'Guardando…' : 'Aceptar y continuar' }}
      </button>
    </template>
  </div>
</template>

<style scoped>
.legal {
  display: grid;
  gap: 16px;
}
.intro {
  margin: 0;
  color: var(--color-text-muted);
}
.legal-doc {
  display: grid;
  gap: 12px;
}
.doc-head {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}
.doc-head h2 {
  margin: 0;
  font-size: 18px;
}
.doc-body {
  max-height: 320px;
  overflow-y: auto;
  padding: 12px 14px;
  border: 1px solid var(--color-border);
  border-radius: var(--radius);
  background: var(--color-surface-alt);
  font-size: 14px;
  line-height: 1.5;
}
.doc-body p {
  margin: 0 0 10px;
  white-space: pre-line;
}
.doc-body p:last-child {
  margin-bottom: 0;
}
.check {
  display: flex;
  align-items: flex-start;
  gap: 10px;
  font-size: 14px;
  cursor: pointer;
}
.check input {
  width: 20px;
  height: 20px;
  margin-top: 1px;
  flex-shrink: 0;
}
.accepted {
  margin: 0;
}
</style>
