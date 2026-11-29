<script setup lang="ts">
import { computed, reactive, ref } from 'vue'
import { RouterLink, useRouter } from 'vue-router'
import AppIcon from '@/components/AppIcon.vue'
import { DEFAULT_PALLET_POSITIONS } from '@/composables/useTrip'
import { searchMatches } from '@/api/matches'
import {
  createShipment,
  publishShipment,
  type CreateShipment,
  type PalletType,
} from '@/api/shipments'
import { useSessionStore } from '@/stores/session'
import { formatEuros, formatM3 } from '@/utils/format'
import { findPlace, knownPlaces } from '@/utils/places'

const TRAILER_PALLETS = DEFAULT_PALLET_POSITIONS

const palletTypes: { id: PalletType; label: string; detail: string; w: number; l: number }[] = [
  { id: 'euro', label: 'Europalé (EPAL)', detail: '120 × 80 cm estándar', w: 1.2, l: 0.8 },
  { id: 'american', label: 'Palé americano', detail: '120 × 100 cm', w: 1.2, l: 1.0 },
  { id: 'other', label: 'Otro formato', detail: 'No estándar / jaula', w: 1.2, l: 1.0 },
]

const flexOptions = [
  { value: 0, label: 'Fecha exacta' },
  { value: 1, label: '±1 día (más opciones y ahorro)' },
  { value: 2, label: '±2 días' },
]

const form = reactive({
  pickup: '',
  delivery: '',
  pickupDate: '',
  pickupFrom: '08:00',
  pickupTo: '13:00',
  deliveryDate: '',
  deliveryFrom: '09:00',
  deliveryTo: '18:00',
  flexDays: 1,
  palletType: 'euro' as PalletType,
  quantity: 4,
  heightCm: 160,
  weightKg: 2400,
  priceEuros: null as number | null,
  stackable: true,
  fragile: false,
  tailLift: false,
  notes: '',
})

const selectedType = computed(() => palletTypes.find((p) => p.id === form.palletType)!)
const volume = computed(
  () => form.quantity * selectedType.value.w * selectedType.value.l * (form.heightCm / 100),
)
const occupancyPct = computed(() => Math.min(100, (form.quantity / TRAILER_PALLETS) * 100))

function changeQuantity(delta: number) {
  form.quantity = Math.max(1, Math.min(TRAILER_PALLETS, form.quantity + delta))
}

const DAY_MS = 24 * 60 * 60 * 1000
/** Fecha y hora locales del formulario → ISO en UTC, desplazada `days` días. */
const at = (date: string, time: string, days = 0) =>
  new Date(new Date(`${date}T${time}`).getTime() + days * DAY_MS).toISOString()

const session = useSessionStore()
const router = useRouter()
const notice = ref('')
const error = ref('')
const sending = ref(false)

/** Comprueba el formulario y devuelve el alta para la API, o un mensaje de error. */
function buildRequest(): CreateShipment | string {
  if (!session.orgId || !session.isShipper)
    return 'Elige una empresa cargadora en la cabecera o en Empresas y vehículos.'
  const pickup = findPlace(form.pickup)
  const dropoff = findPlace(form.delivery)
  if (!pickup || !dropoff)
    return 'Elige la recogida y la entrega de la lista de localidades (o escribe «lat, lon»).'
  if (!form.pickupDate) return 'Indica la fecha de recogida.'
  const deliveryDate = form.deliveryDate || form.pickupDate
  // La flexibilidad amplía la ventana de recogida tantos días como se elijan a cada lado.
  const pickupWindow = {
    from: at(form.pickupDate, form.pickupFrom, -form.flexDays),
    to: at(form.pickupDate, form.pickupTo, form.flexDays),
  }
  const dropoffWindow = {
    from: at(deliveryDate, form.deliveryFrom),
    to: at(deliveryDate, form.deliveryTo, form.flexDays),
  }
  if (pickupWindow.to <= pickupWindow.from || dropoffWindow.to <= dropoffWindow.from)
    return 'Revisa las horas: el final de cada ventana tiene que ser posterior al inicio.'
  const notes = [form.tailLift ? 'Requiere plataforma elevadora (trampilla).' : '', form.notes]
    .filter((n) => n.trim())
    .join(' ')
  return {
    pickup: { location: pickup, address: form.pickup.trim(), ...pickupWindow },
    dropoff: { location: dropoff, address: form.delivery.trim(), ...dropoffWindow },
    items: [
      {
        pallet: form.palletType,
        quantity: form.quantity,
        ...(form.palletType === 'other' ? { lengthMm: 1200, widthMm: 1000 } : {}),
        heightMm: form.heightCm * 10,
        weightKg: form.weightKg,
        stackable: form.stackable,
        fragile: form.fragile,
      },
    ],
    targetPriceCents: form.priceEuros ? Math.round(form.priceEuros * 100) : undefined,
    notes: notes || undefined,
  }
}

async function search() {
  notice.value = ''
  error.value = ''
  const data = buildRequest()
  if (typeof data === 'string') {
    error.value = data
    return
  }
  const orgId = session.orgId!
  sending.value = true
  try {
    const shipment = await createShipment(orgId, data)
    await publishShipment(orgId, shipment.id)
    await searchMatches(orgId, shipment.id)
    await router.push({ path: '/envios', query: { id: shipment.id } })
  } catch (e) {
    error.value = e instanceof Error ? e.message : String(e)
  } finally {
    sending.value = false
  }
}
</script>

<template>
  <RouterLink to="/" class="back-link"
    ><AppIcon name="arrow-left" :size="16" /> Volver a Inicio</RouterLink
  >
  <div class="page-head">
    <div>
      <h1>Publicar mercancía</h1>
      <p class="muted">
        Encuentra camiones con hueco libre en ruta y ahorra frente al flete completo tradicional.
      </p>
    </div>
    <span class="badge badge-dot">Modo cargador · Publicación exprés</span>
  </div>

  <form class="layout" @submit.prevent="search">
    <div class="stack">
      <section class="card section">
        <h2><span class="num">1</span> Puntos de recogida y entrega</h2>
        <label class="field"
          ><span><AppIcon name="building" :size="14" /> Punto de carga (almacén de origen)</span>
          <input v-model="form.pickup" list="places" placeholder="Ej.: Córdoba" required />
        </label>
        <label class="field"
          ><span><AppIcon name="map-pin" :size="14" /> Punto de descarga (destino final)</span>
          <input v-model="form.delivery" list="places" placeholder="Ej.: Sevilla" required />
        </label>
        <datalist id="places">
          <option v-for="p in knownPlaces" :key="p.name" :value="p.name" />
        </datalist>
        <p class="small muted">
          Elige una localidad de la lista o escribe sus coordenadas («37.39, -5.98»). El detalle del
          muelle va en las observaciones.
        </p>
      </section>

      <section class="card section">
        <h2><span class="num">2</span> Fechas y flexibilidad horaria</h2>
        <div class="two-cols">
          <fieldset class="panel window">
            <legend class="small strong">
              <AppIcon name="calendar" :size="14" /> Fecha y ventana de recogida
            </legend>
            <input v-model="form.pickupDate" type="date" aria-label="Fecha de recogida" required />
            <div class="times">
              <input v-model="form.pickupFrom" type="time" aria-label="Recogida desde" />
              <input v-model="form.pickupTo" type="time" aria-label="Recogida hasta" />
            </div>
          </fieldset>
          <fieldset class="panel window">
            <legend class="small strong">
              <AppIcon name="calendar" :size="14" /> Fecha estimada de entrega
            </legend>
            <input v-model="form.deliveryDate" type="date" aria-label="Fecha de entrega" />
            <div class="times">
              <input v-model="form.deliveryFrom" type="time" aria-label="Entrega desde" />
              <input v-model="form.deliveryTo" type="time" aria-label="Entrega hasta" />
            </div>
          </fieldset>
        </div>
        <div class="field">
          Margen de flexibilidad de salida
          <div class="options" role="group" aria-label="Margen de flexibilidad">
            <button
              v-for="opt in flexOptions"
              :key="opt.value"
              type="button"
              class="option"
              :aria-pressed="form.flexDays === opt.value"
              @click="form.flexDays = opt.value"
            >
              {{ opt.label }}
            </button>
          </div>
        </div>
      </section>

      <section class="card section">
        <h2><span class="num">3</span> Detalle de la carga y paletizado</h2>
        <div class="field">
          Formato de unidad de carga
          <div class="pallet-types">
            <label
              v-for="type in palletTypes"
              :key="type.id"
              class="pallet-type"
              :class="{ selected: form.palletType === type.id }"
            >
              <input v-model="form.palletType" type="radio" name="pallet" :value="type.id" />
              <AppIcon name="pallet" :size="20" />
              <span class="strong">{{ type.label }}</span>
              <span class="small muted">{{ type.detail }}</span>
            </label>
          </div>
        </div>
        <div class="three-cols">
          <div class="field">
            Cantidad de palés
            <div class="stepper-input">
              <button type="button" aria-label="Quitar un palé" @click="changeQuantity(-1)">
                <AppIcon name="minus" />
              </button>
              <input
                v-model.number="form.quantity"
                type="number"
                min="1"
                :max="TRAILER_PALLETS"
                aria-label="Cantidad de palés"
              />
              <button type="button" aria-label="Añadir un palé" @click="changeQuantity(1)">
                <AppIcon name="plus" />
              </button>
            </div>
          </div>
          <label class="field"
            >Altura por palé (cm)
            <input v-model.number="form.heightCm" type="number" min="10" max="270" />
          </label>
          <label class="field"
            >Peso total estimado (kg)
            <input v-model.number="form.weightKg" type="number" min="1" />
          </label>
        </div>
        <div class="panel volume">
          <AppIcon name="layers" :size="20" />
          <div>
            <p class="small strong">Volumen total (cálculo automático)</p>
            <p class="small muted">
              {{ form.quantity }} × ({{ selectedType.w.toLocaleString('es-ES') }} ×
              {{ selectedType.l.toLocaleString('es-ES') }} ×
              {{ (form.heightCm / 100).toLocaleString('es-ES') }} m)
            </p>
          </div>
          <strong class="volume-value">{{ formatM3(volume) }}</strong>
        </div>
        <div class="two-cols">
          <label class="field"
            >Precio orientativo (€, opcional)
            <input v-model.number="form.priceEuros" type="number" min="1" step="1" />
          </label>
          <label class="field"
            >Observaciones
            <input v-model="form.notes" maxlength="1900" placeholder="Ej.: muelle 3, de 8 a 13 h" />
          </label>
        </div>
        <div class="checks">
          <label>
            <input v-model="form.stackable" type="checkbox" />
            <span
              ><strong>Mercancía apilable</strong><br /><span class="muted small"
                >Permite doble altura si el tráiler lo admite, mejorando el precio.</span
              ></span
            >
          </label>
          <label>
            <input v-model="form.fragile" type="checkbox" />
            <span
              ><strong>Mercancía frágil</strong><br /><span class="muted small"
                >No remontar otras cargas ni palés encima.</span
              ></span
            >
          </label>
          <label>
            <input v-model="form.tailLift" type="checkbox" />
            <span
              ><strong>Requiere plataforma elevadora (trampilla)</strong><br /><span
                class="muted small"
                >Si en origen o destino no hay muelle de carga.</span
              ></span
            >
          </label>
        </div>
      </section>
    </div>

    <aside class="stack side">
      <section class="availability">
        <p class="eyebrow light">Búsqueda al publicar</p>
        <p>Camiones con hueco en tu trayecto</p>
        <p class="small light">
          Al publicar buscamos viajes que pasan por la recogida y la entrega con capacidad libre
          suficiente.
        </p>
        <div class="occupancy">
          <p class="small">
            Ocupación estimada en tráiler:
            <strong>{{ form.quantity }} / {{ TRAILER_PALLETS }} palés</strong>
          </p>
          <div class="occupancy-bar"><div :style="{ width: `${occupancyPct}%` }" /></div>
        </div>
        <p class="small light">Tarifa media estimada de aprovechamiento:</p>
        <p class="big-price">
          {{ formatEuros(form.quantity * 6000) }} - {{ formatEuros(form.quantity * 7250) }}
        </p>
        <p v-if="notice" class="notice small" role="status">{{ notice }}</p>
        <p v-if="error" class="notice small" role="alert">{{ error }}</p>
        <button type="submit" class="btn btn-primary btn-block" :disabled="sending">
          Buscar transporte compatible <AppIcon name="arrow-right" :size="16" />
        </button>
        <p class="small light center">
          Sin compromiso de contratación. Verás las ofertas de transportistas con camión en ruta.
        </p>
      </section>
      <section class="card">
        <h3>Garantías operativas incluidas</h3>
        <ul class="benefits small">
          <li>
            <AppIcon name="file" />
            <span
              ><strong>e-CMR y trazabilidad GPS</strong><br /><span class="muted"
                >Albarán digital con seguimiento de ruta.</span
              ></span
            >
          </li>
          <li>
            <AppIcon name="shield" />
            <span
              ><strong>Seguro de mercancías incluido</strong><br /><span class="muted"
                >Cobertura de carga según LOTT.</span
              ></span
            >
          </li>
          <li>
            <AppIcon name="clock" />
            <span
              ><strong>Confirmación rápida</strong><br /><span class="muted"
                >Respuesta de transportistas verificados en tránsito.</span
              ></span
            >
          </li>
        </ul>
      </section>
    </aside>
  </form>
</template>

<style scoped>
.layout {
  display: grid;
  grid-template-columns: minmax(0, 1fr) 340px;
  gap: 16px;
  align-items: start;
}
.section {
  display: grid;
  gap: 16px;
}
.section h2 {
  display: flex;
  align-items: center;
  gap: 10px;
  font-size: 18px;
}
.num {
  display: inline-grid;
  place-items: center;
  width: 26px;
  height: 26px;
  border-radius: 50%;
  background: var(--color-primary);
  color: #fff;
  font-size: 12px;
}
.field > span {
  display: inline-flex;
  align-items: center;
  gap: 4px;
}
.two-cols {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(240px, 1fr));
  gap: 16px;
}
.three-cols {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(160px, 1fr));
  gap: 16px;
}
.window {
  display: grid;
  gap: 8px;
  border: 0;
  margin: 0;
}
.window legend {
  display: flex;
  align-items: center;
  gap: 4px;
  float: left;
  margin-bottom: 4px;
  color: var(--color-text-muted);
}
.window input,
.stepper-input input {
  font: inherit;
  min-height: 40px;
  padding: 8px 12px;
  border: 1px solid var(--color-border-strong);
  border-radius: var(--radius);
  background: var(--color-surface);
  color: var(--color-text);
  min-width: 0;
}
.times {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 8px;
}
.options {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(150px, 1fr));
  gap: 8px;
}
.option {
  min-height: 40px;
  border: 1px solid var(--color-border);
  border-radius: var(--radius);
  background: var(--color-surface-alt);
  font: inherit;
  font-weight: 600;
  color: var(--color-text);
  cursor: pointer;
}
.option[aria-pressed='true'] {
  background: var(--color-primary);
  border-color: var(--color-primary);
  color: #fff;
}
.pallet-types {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(160px, 1fr));
  gap: 12px;
}
.pallet-type {
  position: relative;
  display: grid;
  gap: 4px;
  padding: 14px;
  border: 1px solid var(--color-border);
  border-radius: var(--radius);
  background: var(--color-surface-alt);
  color: var(--color-primary);
  cursor: pointer;
}
.pallet-type input {
  position: absolute;
  top: 12px;
  right: 12px;
}
.pallet-type.selected {
  border: 2px solid var(--color-primary-light);
  background: var(--color-surface);
}
.stepper-input {
  display: grid;
  grid-template-columns: 40px 1fr 40px;
  gap: 4px;
}
.stepper-input input {
  text-align: center;
}
.stepper-input button {
  border: 1px solid var(--color-border-strong);
  border-radius: var(--radius);
  background: var(--color-surface);
  color: var(--color-primary);
  cursor: pointer;
}
.volume {
  display: flex;
  align-items: center;
  gap: 12px;
  color: var(--color-primary);
}
.volume-value {
  margin-left: auto;
  font-size: 24px;
}
.checks {
  display: grid;
  gap: 14px;
}
.checks label {
  display: flex;
  align-items: flex-start;
  gap: 12px;
  color: var(--color-primary);
}
.side {
  position: sticky;
  top: 88px;
}
.availability {
  display: grid;
  gap: 10px;
  padding: 24px;
  border-radius: var(--radius);
  background: var(--color-primary);
  color: #fff;
}
.light {
  color: #a9c6d8;
}
.big {
  font-size: 32px;
  font-weight: 700;
}
.occupancy {
  display: grid;
  gap: 8px;
  padding: 12px;
  border-radius: var(--radius);
  background: rgb(255 255 255 / 0.08);
}
.occupancy-bar {
  height: 8px;
  border-radius: 4px;
  background: rgb(255 255 255 / 0.2);
  overflow: hidden;
}
.occupancy-bar div {
  height: 100%;
  background: #bde9ff; /* espacio que ocupará la carga: no es capacidad libre, no va en verde */
}
.big-price {
  font-size: 28px;
  font-weight: 700;
}
.center {
  text-align: center;
}
.notice {
  padding: 10px 12px;
  border-radius: var(--radius);
  background: rgb(255 255 255 / 0.12);
}
.benefits {
  display: grid;
  gap: 12px;
  list-style: none;
  margin: 12px 0 0;
  padding: 0;
}
.benefits li {
  display: flex;
  gap: 10px;
  color: var(--color-primary);
}

@media (max-width: 960px) {
  .layout {
    grid-template-columns: 1fr;
  }
  .side {
    position: static;
  }
}
</style>
