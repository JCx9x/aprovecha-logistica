<script setup lang="ts">
import { computed, ref } from 'vue'
import { RouterLink } from 'vue-router'
import AppIcon from '@/components/AppIcon.vue'
import { activeTrip, matchChat, myCompany, opportunities, TRAILER_PALLETS } from '@/demo/data'
import { formatEuros, formatKg, formatKm } from '@/utils/format'

const props = defineProps<{ id: string }>()

const opportunity = computed(
  () => opportunities.find((o) => o.id === props.id) ?? opportunities[0]!,
)
const trip = activeTrip
const leg = trip.legs[0]!

// Desglose del precio recomendado (céntimos). Ejemplo hasta tener el motor de precios.
const breakdown = computed(() => {
  const total = opportunity.value.priceCents
  const detour = 4500
  const handling = 1500
  const incentive = 3500
  return [
    {
      label: 'Espacio',
      detail: `${opportunity.value.pallets} palés`,
      cents: total - detour - handling - incentive,
    },
    {
      label: 'Compensación desvío',
      detail: `+${formatKm(opportunity.value.detourM)}`,
      cents: detour,
    },
    { label: 'Costes operacionales', detail: 'Maniobra en muelle', cents: handling },
    { label: 'Incentivo anti-vacío', detail: 'Retorno aprovechado', cents: incentive },
  ]
})

const counterEuros = ref<number>(opportunity.value.priceCents / 100)
const suggestions = computed(() => {
  const base = opportunity.value.priceCents / 100
  return [base - 20, base, base + 20]
})
const note = ref('')
const status = ref<'pending' | 'accepted' | 'countered' | 'rejected'>('pending')
const statusLabel = {
  pending: 'Pendiente de confirmación',
  accepted: 'Carga aceptada',
  countered: 'Contraoferta enviada',
  rejected: 'Rechazada',
}

const messages = ref([...matchChat])
const draft = ref('')
function send(text = draft.value) {
  if (!text.trim()) return
  messages.value.push({ mine: true, text, time: 'ahora' })
  draft.value = ''
}
</script>

<template>
  <RouterLink to="/mapa" class="back-link"
    ><AppIcon name="arrow-left" :size="16" /> Volver al mapa de oportunidades</RouterLink
  >

  <section class="card head">
    <div>
      <h1>
        Coincidencia #{{ opportunity.id }} · {{ opportunity.origin }} →
        {{ opportunity.destination }}
      </h1>
      <p class="badges">
        <span
          class="badge badge-dot"
          :class="status === 'accepted' ? 'badge-info' : 'badge-warning'"
          >{{ statusLabel[status] }}</span
        >
        <span v-if="opportunity.highlight" class="badge badge-info">{{
          opportunity.highlight
        }}</span>
      </p>
      <p class="muted small">
        <AppIcon name="truck" :size="14" /> Transportista: <strong>{{ myCompany.name }}</strong> ·
        <AppIcon name="building" :size="14" /> Cargador: <strong>Conservas Ejemplo S.L.</strong>
      </p>
    </div>
    <div class="head-actions">
      <button class="btn" type="button"><AppIcon name="share" :size="16" /> Compartir ficha</button>
      <button class="btn" type="button"><AppIcon name="print" :size="16" /> Hoja de ruta</button>
    </div>
  </section>

  <div class="layout">
    <div class="stack">
      <div class="two-cols">
        <section class="card summary">
          <h2><AppIcon name="truck" /> Tu camión en tránsito</h2>
          <p class="muted small">{{ trip.vehicle }} · {{ trip.plate }}</p>
          <dl class="kv small">
            <dt>Tramo afectado</dt>
            <dd class="link-color">{{ leg.from }} → {{ leg.to }}</dd>
            <dt>Posición actual</dt>
            <dd>A-4 P.K. 194</dd>
            <dt>Peso disponible</dt>
            <dd>{{ formatKg(leg.freeKg) }}</dd>
          </dl>
          <div class="panel small">
            <p class="cap-head">
              <span>Capacidad en semirremolque</span>
              <strong>{{ leg.freePallets }} / {{ TRAILER_PALLETS }} libres</strong>
            </p>
            <div class="cap-bar" aria-hidden="true">
              <span class="occ" :style="{ flex: TRAILER_PALLETS - leg.freePallets }" />
              <span class="this" :style="{ flex: opportunity.pallets }" />
              <span class="free" :style="{ flex: leg.freePallets - opportunity.pallets }" />
            </div>
            <p class="cap-legend muted">
              <span><i class="sw occ" /> {{ TRAILER_PALLETS - leg.freePallets }} cargados</span>
              <span><i class="sw this" /> {{ opportunity.pallets }} esta carga</span>
              <span
                ><i class="sw free" /> {{ leg.freePallets - opportunity.pallets }} libres
                después</span
              >
            </p>
          </div>
        </section>
        <section class="card summary">
          <h2><AppIcon name="package" /> Mercancía ofertada</h2>
          <p class="muted small">Conservas Ejemplo S.L.</p>
          <dl class="kv small">
            <dt>Carga</dt>
            <dd>{{ opportunity.origin }}</dd>
            <dt>Entrega</dt>
            <dd>{{ opportunity.destination }}</dd>
            <dt>Bultos</dt>
            <dd>{{ opportunity.pallets }} palés · {{ formatKg(opportunity.weightKg) }}</dd>
            <dt>Tipología</dt>
            <dd>{{ opportunity.goods }}</dd>
            <dt>Ventana</dt>
            <dd>{{ opportunity.window }}</dd>
            <dt>Impacto en ruta</dt>
            <dd class="link-color">
              +{{ formatKm(opportunity.detourM) }} (+{{ opportunity.detourMin }} min)
            </dd>
          </dl>
        </section>
      </div>

      <section class="card pricing">
        <div class="pricing-head">
          <div>
            <p class="small strong">
              Precio recomendado
              <span class="badge badge-info">Editable</span>
              <span class="badge badge-info">Negociable</span>
              <span class="badge badge-info">Transparente</span>
            </p>
            <p>
              <span class="price">{{ formatEuros(opportunity.priceCents) }}</span>
              <span class="muted small">
                ({{ formatEuros(opportunity.pricePerPalletCents) }} / palé · IVA no incl.)</span
              >
            </p>
          </div>
        </div>
        <div class="breakdown">
          <div v-for="b in breakdown" :key="b.label" class="panel">
            <p class="small muted">{{ b.label }}</p>
            <p class="bd-row small">
              <span>{{ b.detail }}</span>
              <strong>+{{ formatEuros(b.cents) }}</strong>
            </p>
          </div>
        </div>

        <form class="counter panel" @submit.prevent="status = 'countered'">
          <h3>Proponer contraoferta o ajustar importe</h3>
          <div class="counter-grid">
            <label class="field"
              >Importe neto propuesto (€)
              <input v-model.number="counterEuros" type="number" min="1" step="1" />
            </label>
            <label class="field"
              >Justificación (opcional)
              <input v-model="note" placeholder="Ej.: tiempo extra de amarre o carga urgente" />
            </label>
          </div>
          <p class="small suggestions">
            Sugeridos:
            <button
              v-for="s in suggestions"
              :key="s"
              type="button"
              class="tag"
              @click="counterEuros = s"
            >
              {{ formatEuros(s * 100) }}
            </button>
          </p>
          <div class="counter-actions">
            <button type="button" class="btn btn-link danger" @click="status = 'rejected'">
              Rechazar sin penalización
            </button>
            <button type="submit" class="btn">
              <AppIcon name="send" :size="16" /> Contraofertar
            </button>
            <button type="button" class="btn btn-primary" @click="status = 'accepted'">
              <AppIcon name="check-circle" :size="16" /> Aceptar ({{
                formatEuros(opportunity.priceCents)
              }})
            </button>
          </div>
        </form>
      </section>
    </div>

    <aside class="chat card">
      <header class="chat-head">
        <span class="avatar" aria-hidden="true"><AppIcon name="user" /></span>
        <div>
          <p class="strong">Cargador · Tráfico</p>
          <p class="small light">Conservas Ejemplo S.L.</p>
        </div>
      </header>
      <ol class="messages">
        <li v-for="(m, i) in messages" :key="i" :class="{ mine: m.mine }">
          <p class="bubble">{{ m.text }}</p>
          <span class="small muted">{{ m.time }} h · {{ m.mine ? 'Tú' : 'Cargador' }}</span>
        </li>
      </ol>
      <div class="quick">
        <button type="button" class="tag" @click="send('Llego en 20 min')">Llego en 20 min</button>
        <button type="button" class="tag" @click="send('¿Hay muelle libre?')">
          ¿Muelle libre?
        </button>
      </div>
      <form class="composer" @submit.prevent="send()">
        <label class="visually-hidden" for="chat-input">Mensaje</label>
        <input id="chat-input" v-model="draft" placeholder="Escribe al cargador…" />
        <button type="submit" class="btn btn-dark" aria-label="Enviar mensaje">
          <AppIcon name="send" :size="16" />
        </button>
      </form>
    </aside>
  </div>
</template>

<style scoped>
.head {
  display: flex;
  flex-wrap: wrap;
  justify-content: space-between;
  gap: 16px;
  margin-bottom: 16px;
}
.head h1 {
  font-size: 24px;
}
.badges {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
  margin: 8px 0;
}
.head-actions {
  display: flex;
  gap: 8px;
  align-items: flex-start;
}
.layout {
  display: grid;
  grid-template-columns: minmax(0, 1fr) 360px;
  gap: 16px;
  align-items: start;
}
.two-cols {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(260px, 1fr));
  gap: 16px;
}
.summary {
  display: grid;
  gap: 10px;
  align-content: start;
}
.summary h2 {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 17px;
}
.kv {
  display: grid;
  grid-template-columns: auto 1fr;
  gap: 8px 12px;
  margin: 0;
}
.kv dt {
  color: var(--color-text-muted);
}
.kv dd {
  margin: 0;
  text-align: right;
  font-weight: 600;
}
.link-color {
  color: var(--color-primary-light);
}
.cap-head {
  display: flex;
  justify-content: space-between;
  margin-bottom: 6px;
}
.cap-bar {
  display: flex;
  height: 10px;
  border-radius: 4px;
  overflow: hidden;
}
.occ {
  background: var(--color-occupied);
}
.this {
  background: var(--color-primary);
}
.free {
  background: var(--color-free);
}
.cap-legend {
  display: flex;
  flex-wrap: wrap;
  gap: 4px 12px;
  margin-top: 6px;
}
.cap-legend span {
  display: inline-flex;
  align-items: center;
  gap: 4px;
}
.sw {
  display: inline-block;
  width: 10px;
  height: 10px;
  border-radius: 2px;
}
.pricing {
  display: grid;
  gap: 16px;
}
.pricing-head p.small {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 6px;
  margin-bottom: 4px;
}
.breakdown {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(150px, 1fr));
  gap: 8px;
}
.bd-row {
  display: flex;
  justify-content: space-between;
  gap: 8px;
}
.counter {
  display: grid;
  gap: 12px;
  padding: 16px;
}
.counter-grid {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(200px, 1fr));
  gap: 12px;
}
.suggestions {
  display: flex;
  align-items: center;
  gap: 6px;
}
.suggestions .tag,
.quick .tag {
  border: 1px solid var(--color-border);
  background: var(--color-surface);
  font: inherit;
  font-size: 12px;
  cursor: pointer;
}
.counter-actions {
  display: flex;
  flex-wrap: wrap;
  justify-content: flex-end;
  gap: 8px;
}
.counter-actions .danger {
  color: var(--color-error);
  margin-right: auto;
}
.chat {
  display: grid;
  grid-template-rows: auto 1fr auto auto;
  padding: 0;
  overflow: hidden;
  position: sticky;
  top: 88px;
  max-height: calc(100vh - 120px);
}
.chat-head {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 14px 16px;
  background: var(--color-primary);
  color: #fff;
}
.light {
  color: #a9c6d8;
}
.avatar {
  display: inline-grid;
  place-items: center;
  width: 36px;
  height: 36px;
  border-radius: 50%;
  background: var(--color-primary-light);
}
.messages {
  display: grid;
  align-content: start;
  gap: 12px;
  list-style: none;
  margin: 0;
  padding: 16px;
  overflow-y: auto;
}
.messages li {
  display: grid;
  gap: 4px;
  max-width: 85%;
}
.messages li.mine {
  justify-self: end;
  text-align: right;
}
.bubble {
  padding: 10px 12px;
  border-radius: var(--radius);
  background: var(--color-surface-alt);
  text-align: left;
}
.mine .bubble {
  background: var(--color-primary-light);
  color: #fff;
}
.quick {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
  padding: 0 16px 8px;
}
.composer {
  display: flex;
  gap: 8px;
  padding: 12px 16px;
  border-top: 1px solid var(--color-border);
}
.composer input {
  flex: 1;
  min-width: 0;
  font: inherit;
  padding: 8px 12px;
  border: 1px solid var(--color-border-strong);
  border-radius: var(--radius);
}

@media (max-width: 960px) {
  .layout {
    grid-template-columns: 1fr;
  }
  .chat {
    position: static;
    max-height: none;
  }
}
</style>
