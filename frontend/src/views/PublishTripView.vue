<script setup lang="ts">
import { computed, reactive, ref } from 'vue'
import { RouterLink } from 'vue-router'
import AppIcon from '@/components/AppIcon.vue'
import CapacityBar from '@/components/CapacityBar.vue'
import { TRAILER_PALLETS } from '@/demo/data'
import { formatEuros, formatKg } from '@/utils/format'

const steps = [
  'Origen y destino',
  'Fecha y estado',
  'Vehículo y capacidad',
  'Paradas y desvío máximo',
  'Revisar y publicar',
]
const current = ref(0)

const form = reactive({
  origin: 'Madrid (CTM)',
  destination: 'Valencia (Puerto)',
  status: 'planned' as 'planned' | 'in_progress',
  departure: '',
  flexibilityH: 2,
  loadedPallets: 18,
  stop: 'Motilla del Palancar (Cuenca)',
  maxDetourKm: 25,
  maxDetourMin: 30,
})

const freePallets = computed(() => Math.max(0, TRAILER_PALLETS - form.loadedPallets))
// Estimación orientativa hasta tener el motor de precios: 21-32 € por palé libre.
const estimate = computed(() => ({
  min: freePallets.value * 2100,
  max: freePallets.value * 3200,
}))

const notice = ref('')
function publish() {
  notice.value = 'Borrador guardado. La publicación se activará cuando la API de viajes esté lista.'
}
</script>

<template>
  <RouterLink to="/" class="back-link"
    ><AppIcon name="arrow-left" :size="16" /> Volver a Inicio</RouterLink
  >
  <div class="page-head">
    <div>
      <h1>Publicar viaje</h1>
      <p class="muted">Publica tu ruta y rentabiliza el espacio libre de tu camión por tramos</p>
    </div>
    <span class="badge"
      ><AppIcon name="shield" :size="14" /> Borrador guardado automáticamente</span
    >
  </div>

  <ol class="stepper card">
    <li
      v-for="(label, i) in steps"
      :key="label"
      :class="{ done: i < current, active: i === current }"
    >
      <button type="button" @click="current = i">
        <span class="dot">
          <AppIcon v-if="i < current" name="check" :size="14" />
          <template v-else>{{ i + 1 }}</template>
        </span>
        <span class="step-text">
          <span class="small muted">Paso {{ i + 1 }}</span>
          <span class="strong">{{ label }}</span>
        </span>
      </button>
    </li>
  </ol>

  <div class="layout">
    <form class="stack" @submit.prevent="publish">
      <section class="card section" :class="{ focus: current === 0 }">
        <h2><span class="num">1</span> Origen y destino</h2>
        <div class="two-cols">
          <label class="field">Origen de carga <input v-model="form.origin" required /></label>
          <label class="field">Destino final <input v-model="form.destination" required /></label>
        </div>
        <div class="map-placeholder" aria-hidden="true">
          <AppIcon name="map" :size="28" />
          <span class="small">Mapa de la ruta (pendiente de integrar el proveedor de mapas)</span>
        </div>
        <div class="chips small">
          <span class="tag"><AppIcon name="route" :size="14" /> Corredor A-3</span>
          <span class="tag">355 km</span>
          <span class="tag"><AppIcon name="clock" :size="14" /> 3 h 45 min</span>
        </div>
      </section>

      <section class="card section" :class="{ focus: current === 1 }">
        <h2><span class="num">2</span> Fecha y estado</h2>
        <div class="three-cols">
          <div class="field">
            Estado del viaje
            <div class="segmented" role="group" aria-label="Estado del viaje">
              <button
                type="button"
                :aria-pressed="form.status === 'planned'"
                @click="form.status = 'planned'"
              >
                Previsto
              </button>
              <button
                type="button"
                :aria-pressed="form.status === 'in_progress'"
                @click="form.status = 'in_progress'"
              >
                En curso
              </button>
            </div>
          </div>
          <label class="field"
            >Fecha y hora de salida <input v-model="form.departure" type="datetime-local"
          /></label>
          <label class="field"
            >Flexibilidad horaria
            <select v-model.number="form.flexibilityH">
              <option :value="0">Hora exacta</option>
              <option :value="1">±1 hora</option>
              <option :value="2">±2 horas</option>
              <option :value="4">±4 horas</option>
            </select>
          </label>
        </div>
      </section>

      <section class="card section" :class="{ focus: current === 2 }">
        <h2><span class="num">3</span> Vehículo y capacidad</h2>
        <div class="vehicle panel">
          <span class="vehicle-icon"><AppIcon name="truck" :size="22" /></span>
          <div>
            <p class="strong">Tráiler de lona · 13,60 m</p>
            <p class="muted small">{{ TRAILER_PALLETS }} palés · Matrícula 4820-LBC</p>
          </div>
          <span class="badge"
            ><AppIcon name="weight" :size="14" /> Peso máx. disponible: {{ formatKg(10500) }}</span
          >
        </div>
        <label class="field"
          >Palés ya cargados
          <input v-model.number="form.loadedPallets" type="number" min="0" :max="TRAILER_PALLETS" />
        </label>
        <CapacityBar label="Ocupación actual" :free="freePallets" :total="TRAILER_PALLETS" />
      </section>

      <section class="card section" :class="{ focus: current === 3 }">
        <h2><span class="num">4</span> Paradas y desvío máximo</h2>
        <label class="field"
          >Parada intermedia
          <input v-model="form.stop" />
        </label>
        <div class="two-cols">
          <label class="field range">
            <span class="range-head"
              >Desvío máximo (distancia) <strong>{{ form.maxDetourKm }} km</strong></span
            >
            <input v-model.number="form.maxDetourKm" type="range" min="5" max="60" />
          </label>
          <label class="field range">
            <span class="range-head"
              >Desvío máximo (tiempo) <strong>{{ form.maxDetourMin }} min</strong></span
            >
            <input v-model.number="form.maxDetourMin" type="range" min="10" max="90" step="5" />
          </label>
        </div>
      </section>
    </form>

    <aside class="card summary">
      <p class="eyebrow">Resumen de rentabilidad</p>
      <h2>Aprovechamiento estimado</h2>
      <div class="estimate">
        <p class="small">Potencial de ingreso extra en ruta</p>
        <p class="estimate-value">
          {{ formatEuros(estimate.min) }} - {{ formatEuros(estimate.max) }}
        </p>
        <p class="small">
          Calculado para {{ freePallets }} palés libres en {{ form.origin }} →
          {{ form.destination }}
        </p>
      </div>
      <ul class="benefits small">
        <li>
          <AppIcon name="file" />
          <span
            ><strong>e-CMR integrado</strong><br /><span class="muted"
              >Carta de porte digital automática.</span
            ></span
          >
        </li>
        <li>
          <AppIcon name="euro" />
          <span
            ><strong>Sin coste fijo</strong><br /><span class="muted"
              >Solo comisión al confirmar carga.</span
            ></span
          >
        </li>
        <li>
          <AppIcon name="shield" />
          <span
            ><strong>Pago garantizado</strong><br /><span class="muted"
              >Liquidación tras la firma de entrega.</span
            ></span
          >
        </li>
      </ul>
      <p v-if="notice" class="notice small" role="status">{{ notice }}</p>
      <div class="summary-actions">
        <button
          type="button"
          class="btn btn-secondary"
          :disabled="current === 0"
          @click="current--"
        >
          <AppIcon name="arrow-left" :size="16" /> Anterior
        </button>
        <button
          v-if="current < steps.length - 1"
          type="button"
          class="btn btn-dark"
          @click="current++"
        >
          Siguiente <AppIcon name="arrow-right" :size="16" />
        </button>
        <button v-else type="button" class="btn btn-primary" @click="publish">
          Publicar viaje
        </button>
      </div>
    </aside>
  </div>
</template>

<style scoped>
.stepper {
  display: grid;
  grid-template-columns: repeat(5, minmax(0, 1fr));
  gap: 8px;
  list-style: none;
  margin: 0 0 16px;
  padding: 12px;
}
.stepper button {
  display: flex;
  align-items: center;
  gap: 10px;
  width: 100%;
  border: 0;
  border-radius: var(--radius);
  padding: 8px;
  background: transparent;
  font: inherit;
  text-align: left;
  color: var(--color-primary);
  cursor: pointer;
}
.stepper .active button {
  background: var(--color-surface-alt);
}
.dot {
  display: inline-grid;
  place-items: center;
  width: 32px;
  height: 32px;
  flex-shrink: 0;
  border-radius: 50%;
  border: 1px solid var(--color-border-strong);
  font-weight: 600;
}
.done .dot,
.active .dot {
  background: var(--color-primary);
  border-color: var(--color-primary);
  color: #fff;
}
.step-text {
  display: grid;
  line-height: 1.3;
  font-size: 13px;
}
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
.section.focus {
  border-color: var(--color-primary-light);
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
  width: 24px;
  height: 24px;
  border-radius: 50%;
  background: var(--color-surface-alt);
  font-size: 12px;
}
.two-cols {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(220px, 1fr));
  gap: 16px;
}
.three-cols {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(180px, 1fr));
  gap: 16px;
}
.map-placeholder {
  display: grid;
  place-items: center;
  gap: 4px;
  min-height: 120px;
  border: 1px dashed var(--color-border-strong);
  border-radius: var(--radius);
  background: var(--color-surface-alt);
  color: var(--color-text-muted);
}
.chips {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}
.chips .tag {
  display: inline-flex;
  align-items: center;
  gap: 4px;
}
.vehicle {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 12px;
}
.vehicle .badge {
  margin-left: auto;
  background: var(--color-surface);
}
.vehicle-icon {
  display: inline-grid;
  place-items: center;
  width: 44px;
  height: 44px;
  border-radius: var(--radius);
  background: var(--color-primary);
  color: #fff;
}
.range-head {
  display: flex;
  justify-content: space-between;
}
.range-head strong {
  color: var(--color-primary-light);
  font-size: 16px;
}
.summary {
  display: grid;
  gap: 16px;
  position: sticky;
  top: 88px;
}
.estimate {
  display: grid;
  gap: 4px;
  padding: 20px;
  border-radius: var(--radius);
  background: var(--color-primary);
  color: #cfe3ec;
}
.estimate-value {
  font-size: 28px;
  font-weight: 700;
  color: #fff;
}
.benefits {
  display: grid;
  gap: 12px;
  list-style: none;
  margin: 0;
  padding: 0;
}
.benefits li {
  display: flex;
  gap: 10px;
  color: var(--color-primary);
}
.notice {
  padding: 10px 12px;
  border-radius: var(--radius);
  background: var(--color-primary-soft);
  color: var(--color-primary);
}
.summary-actions {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 8px;
}

@media (max-width: 960px) {
  .layout {
    grid-template-columns: 1fr;
  }
  .summary {
    position: static;
  }
  .stepper {
    grid-template-columns: 1fr;
  }
}
</style>
