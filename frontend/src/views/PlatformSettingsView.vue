<script setup lang="ts">
/**
 * Ajustes de la plataforma para el operador: comisión, cancelación, retraso del pago al
 * transportista, parámetros del precio recomendado y conservación de las posiciones GPS. Se
 * guardan en el servidor y valen al momento; "Por defecto" vuelve al valor de la configuración
 * del despliegue.
 */
import { computed, onMounted, reactive, ref } from 'vue'
import OperatorNav from '@/components/OperatorNav.vue'
import {
  getPlatformSettings,
  updatePlatformSettings,
  type PlatformSetting,
  type SettingKey,
} from '@/api/settings'
import { formatDateTime } from '@/utils/trip'

interface FieldInfo {
  label: string
  help: string
  unit: string
  /** Se edita en euros y se guarda en céntimos. */
  euros?: boolean
}

const fields: Record<SettingKey, FieldInfo> = {
  bookingFeePercent: {
    label: 'Comisión de la plataforma',
    help: 'Porcentaje del precio pactado a cargo del transportista. Vale para las reservas nuevas.',
    unit: '%',
  },
  payoutDelayHours: {
    label: 'Retraso del pago al transportista',
    help: 'Horas tras la entrega antes de transferir, para dar margen a una incidencia.',
    unit: 'h',
  },
  cancellationFreeHours: {
    label: 'Cancelación gratuita hasta',
    help: 'Horas antes del inicio de la ventana de recogida en las que el cargador cancela gratis.',
    unit: 'h',
  },
  cancellationLateFeePercent: {
    label: 'Penalización por cancelación tardía',
    help: 'Porcentaje del precio que pierde el cargador y cobra el transportista.',
    unit: '%',
  },
  pricingCostPerKmCents: {
    label: 'Coste por km',
    help: 'Coste de mover el camión cargado un kilómetro.',
    unit: '€/km',
    euros: true,
  },
  pricingMarginPercent: {
    label: 'Margen del transportista',
    help: 'Se suma al coste del espacio, el desvío y la carga y descarga.',
    unit: '%',
  },
  pricingMinimumCents: {
    label: 'Precio mínimo',
    help: 'El precio recomendado nunca baja de aquí.',
    unit: '€',
    euros: true,
  },
  trackingRetentionDays: {
    label: 'Conservación de las posiciones GPS',
    help: 'Días que se guardan las posiciones tras la entrega; luego se borran solas. La prueba de entrega no se borra. Acortarlo vale también para los seguimientos ya cerrados.',
    unit: 'días',
  },
}

const groups: { title: string; keys: SettingKey[] }[] = [
  { title: 'Reservas y cobro', keys: ['bookingFeePercent', 'payoutDelayHours'] },
  { title: 'Cancelación', keys: ['cancellationFreeHours', 'cancellationLateFeePercent'] },
  {
    title: 'Precio recomendado',
    keys: ['pricingCostPerKmCents', 'pricingMarginPercent', 'pricingMinimumCents'],
  },
  { title: 'Privacidad', keys: ['trackingRetentionDays'] },
]

const settings = ref<Record<string, PlatformSetting>>({})
/** Valores del formulario tal y como se editan (euros para los importes). */
const form = reactive<Record<string, string>>({})
const loading = ref(true)
const saving = ref(false)
const error = ref('')
const saved = ref(false)

const toForm = (s: PlatformSetting, value = s.value) =>
  String(fields[s.key].euros ? value / 100 : value).replace('.', ',')

function apply(list: PlatformSetting[]) {
  settings.value = Object.fromEntries(list.map((s) => [s.key, s]))
  for (const s of list) form[s.key] = toForm(s)
}

async function load() {
  loading.value = true
  error.value = ''
  try {
    apply((await getPlatformSettings()).settings)
  } catch (e) {
    error.value = e instanceof Error ? e.message : String(e)
  } finally {
    loading.value = false
  }
}

/** Valor del formulario en la unidad del servidor, o `NaN` si no es un número. */
function parsed(key: SettingKey): number {
  const raw = (form[key] ?? '').trim().replace(',', '.')
  if (raw === '') return NaN
  const n = Number(raw)
  return fields[key].euros ? Math.round(n * 100) : n
}

const changes = computed(() => {
  const out: Partial<Record<SettingKey, number>> = {}
  for (const s of Object.values(settings.value)) {
    const n = parsed(s.key)
    if (!Number.isNaN(n) && n !== s.value) out[s.key] = n
  }
  return out
})
const invalid = computed(() =>
  Object.values(settings.value).some((s) => Number.isNaN(parsed(s.key))),
)

function range(s: PlatformSetting) {
  const f = fields[s.key]
  const show = (v: number) => toForm(s, v)
  return `Entre ${show(s.min)} y ${show(s.max)} ${f.unit}`
}

async function save(values: Partial<Record<SettingKey, number | null>>) {
  saving.value = true
  error.value = ''
  saved.value = false
  try {
    apply((await updatePlatformSettings(values)).settings)
    saved.value = true
  } catch (e) {
    error.value = e instanceof Error ? e.message : String(e)
  } finally {
    saving.value = false
  }
}

onMounted(load)
</script>

<template>
  <div class="page-head">
    <div>
      <p class="eyebrow">Backoffice</p>
      <h1>Ajustes de la plataforma</h1>
      <p class="muted">Los cambios valen al momento para las operaciones nuevas.</p>
    </div>
  </div>
  <OperatorNav />

  <p v-if="loading" class="card muted">Cargando ajustes…</p>
  <form v-else-if="Object.keys(settings).length" class="settings" @submit.prevent="save(changes)">
    <section v-for="g in groups" :key="g.title" class="card group">
      <h2>{{ g.title }}</h2>
      <template v-for="key in g.keys" :key="key">
        <div v-if="settings[key]" class="setting" :data-key="key">
          <label class="field">
            {{ fields[key].label }}
            <span class="input-unit">
              <input v-model="form[key]" inputmode="decimal" :aria-describedby="`${key}-help`" />
              <span class="unit">{{ fields[key].unit }}</span>
            </span>
          </label>
          <p :id="`${key}-help`" class="small muted">
            {{ fields[key].help }} {{ range(settings[key]) }}.
          </p>
          <p class="small muted">
            <template v-if="settings[key].updatedAt">
              Cambiado el {{ formatDateTime(settings[key].updatedAt) }} · por defecto
              {{ toForm(settings[key], settings[key].defaultValue) }} {{ fields[key].unit }}
              <button
                class="btn-link"
                type="button"
                :disabled="saving"
                @click="save({ [key]: null })"
              >
                Volver al valor por defecto
              </button>
            </template>
            <template v-else>Valor por defecto</template>
          </p>
        </div>
      </template>
    </section>

    <p v-if="error" class="error" role="alert">{{ error }}</p>
    <p v-else-if="saved" class="success" role="status">Ajustes guardados.</p>
    <div class="actions">
      <button
        class="btn btn-primary"
        type="submit"
        :disabled="saving || invalid || !Object.keys(changes).length"
      >
        Guardar cambios
      </button>
    </div>
  </form>
  <p v-else-if="error" class="error" role="alert">{{ error }}</p>
</template>

<style scoped>
.settings {
  display: grid;
  gap: 16px;
}
.group {
  display: grid;
  gap: 16px;
}
.group h2 {
  margin: 0;
  font-size: 18px;
}
.setting {
  display: grid;
  gap: 4px;
}
.setting p {
  margin: 0;
}
.input-unit {
  display: flex;
  align-items: center;
  gap: 8px;
  max-width: 240px;
}
.input-unit input {
  flex: 1;
  min-width: 0;
}
.unit {
  color: var(--color-text-muted);
  white-space: nowrap;
}
.btn-link {
  background: none;
  border: 0;
  padding: 0;
  margin-left: 4px;
  color: var(--color-primary-light);
  font: inherit;
  text-decoration: underline;
  cursor: pointer;
}
.actions {
  display: flex;
  justify-content: flex-end;
}
.success {
  color: var(--color-primary);
  margin: 0;
}
</style>
