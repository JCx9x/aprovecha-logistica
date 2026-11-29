<script setup lang="ts">
import { RouterLink } from 'vue-router'
import AppIcon from '@/components/AppIcon.vue'
import OfficialSeal from '@/components/OfficialSeal.vue'
import { demoOperation, operationSteps } from '@/demo/data'
import { formatEuros, formatKg } from '@/utils/format'

const op = demoOperation
</script>

<template>
  <RouterLink to="/" class="back-link"
    ><AppIcon name="arrow-left" :size="16" /> Volver a Inicio</RouterLink
  >

  <section class="card head">
    <h1>
      Operación en curso · {{ op.origin }} → {{ op.destination }}
      <span class="badge badge-info badge-dot">En tránsito</span>
    </h1>
    <div class="head-actions">
      <button type="button" class="btn btn-danger-soft">
        <AppIcon name="alert" :size="16" /> Abrir incidencia
      </button>
      <button type="button" class="btn"><AppIcon name="file" :size="16" /> Ver e-CMR</button>
    </div>
  </section>

  <p class="demo-note small" role="note">
    <AppIcon name="alert" :size="14" /> Datos de ejemplo: esta pantalla se conectará cuando exista
    la API de reservas y seguimiento.
  </p>
  <ol class="card timeline" aria-label="Estado de la operación">
    <li v-for="(s, i) in operationSteps" :key="s.label" :class="s.state">
      <span class="step-dot">
        <AppIcon
          :name="s.state === 'done' ? 'check' : s.state === 'current' ? 'truck' : 'package'"
          :size="16"
        />
      </span>
      <span class="strong">{{ i + 1 }}. {{ s.label }}</span>
      <span class="small muted">{{ s.detail }}</span>
    </li>
  </ol>

  <div class="layout">
    <section class="card tracking">
      <header class="tracking-head">
        <AppIcon name="navigation" :size="20" />
        <div>
          <p class="strong">Última posición GPS: A-4 P.K. 278 (Andújar)</p>
          <p class="small light">Actualizado hoy, 13:12 h (hace 2 min)</p>
        </div>
        <span class="speed small"><AppIcon name="gauge" :size="14" /> 86 km/h · ETA 14:25 h</span>
      </header>
      <div class="map" aria-hidden="true">
        <svg viewBox="0 0 400 200">
          <path d="M30 40 L210 120" stroke="var(--color-primary)" stroke-width="4" />
          <path
            d="M210 120 L370 170"
            stroke="var(--color-primary)"
            stroke-width="4"
            stroke-dasharray="8 6"
          />
          <circle cx="30" cy="40" r="6" fill="var(--color-primary)" />
          <circle
            cx="210"
            cy="120"
            r="9"
            fill="var(--color-primary-light)"
            stroke="#fff"
            stroke-width="3"
          />
          <circle
            cx="370"
            cy="170"
            r="6"
            fill="#fff"
            stroke="var(--color-primary)"
            stroke-width="3"
          />
          <text x="42" y="36">{{ op.origin }}</text>
          <text x="222" y="114">{{ op.plate }}</text>
          <text x="250" y="190">{{ op.destination }}</text>
        </svg>
      </div>
      <dl class="facts">
        <div class="panel">
          <dt class="eyebrow">Carga y mercancía</dt>
          <dd>{{ op.pallets }} palés ({{ formatKg(op.weightKg) }}) · {{ op.goods }}</dd>
        </div>
        <div class="panel">
          <dt class="eyebrow">Vehículo asignado</dt>
          <dd>{{ op.vehicle }} ({{ op.plate }})</dd>
        </div>
        <div class="panel">
          <dt class="eyebrow">Conductor</dt>
          <dd>{{ op.driver }}</dd>
        </div>
        <div class="panel">
          <dt class="eyebrow">Cargador</dt>
          <dd>{{ op.shipper }}</dd>
        </div>
      </dl>
    </section>

    <aside class="stack">
      <section class="card payment">
        <div class="row">
          <span class="badge badge-info"
            ><AppIcon name="shield" :size="14" /> Pago retenido hasta la entrega</span
          >
          <span class="eyebrow">Custodia segura</span>
        </div>
        <div class="panel row">
          <span class="muted">Importe en custodia</span>
          <span class="price">{{ formatEuros(op.priceCents, true) }}</span>
        </div>
        <p class="small muted">
          La liberación se ejecuta al confirmar la entrega y registrar la firma digital del e-CMR en
          destino.
        </p>
      </section>

      <section class="card pod">
        <div class="row">
          <h2>Prueba de entrega</h2>
          <span class="badge">e-CMR activo</span>
        </div>
        <div class="seal-row">
          <OfficialSeal :size="72" />
          <p class="small muted">
            Cuando el receptor firme, el e-CMR quedará sellado por JunCan y se liberará el pago.
          </p>
        </div>
        <p class="row small strong">
          Fotos de la carga y entrega <span class="muted">2 de 3</span>
        </p>
        <div class="photos">
          <div class="photo">
            <AppIcon name="pallet" :size="28" /><span class="small">11:42 h · Origen</span>
          </div>
          <div class="photo">
            <AppIcon name="pallet" :size="28" /><span class="small">11:42 h · Origen</span>
          </div>
          <button type="button" class="photo add">
            <AppIcon name="camera" :size="24" /><span class="small">Añadir foto en destino</span>
          </button>
        </div>
        <p class="small strong">Firma del receptor</p>
        <div class="panel signature small">
          <p><AppIcon name="edit" :size="14" /> <strong>Pendiente de firma en destino</strong></p>
          <p class="muted">{{ op.destination }}</p>
          <button type="button" class="btn btn-secondary btn-block">
            <AppIcon name="qr" :size="16" /> Mostrar código QR para firma rápida
          </button>
        </div>
      </section>

      <section class="card problem">
        <div>
          <h3>¿Algún problema en ruta?</h3>
          <p class="small muted">Asistencia de tráfico 24 h</p>
        </div>
        <button type="button" class="btn btn-danger-soft">
          <AppIcon name="alert" :size="16" /> Abrir incidencia
        </button>
      </section>
    </aside>
  </div>
</template>

<style scoped>
.demo-note {
  display: flex;
  align-items: center;
  gap: 6px;
  margin: 0 0 12px;
  padding: 8px 12px;
  border-radius: var(--radius);
  background: var(--color-warning-soft);
}
.head {
  display: flex;
  flex-wrap: wrap;
  justify-content: space-between;
  align-items: center;
  gap: 16px;
  margin-bottom: 16px;
}
.head h1 {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 12px;
  font-size: 24px;
}
.head-actions {
  display: flex;
  gap: 8px;
}
.timeline {
  display: grid;
  grid-template-columns: repeat(5, 1fr);
  list-style: none;
  margin: 0 0 16px;
}
.timeline li {
  position: relative;
  display: grid;
  justify-items: center;
  gap: 4px;
  text-align: center;
  font-size: 13px;
  color: var(--color-primary);
}
.timeline li:not(:last-child)::after {
  content: '';
  position: absolute;
  top: 17px;
  left: calc(50% + 24px);
  right: calc(-50% + 24px);
  height: 2px;
  background: var(--color-border);
}
.timeline li.done:not(:last-child)::after {
  background: var(--color-primary-light);
}
.step-dot {
  display: grid;
  place-items: center;
  width: 36px;
  height: 36px;
  border-radius: 50%;
  background: var(--color-surface-alt);
  color: var(--color-text-muted);
}
.done .step-dot {
  background: var(--color-primary-soft);
  color: var(--color-primary-light);
}
.current .step-dot {
  background: var(--color-primary);
  color: #fff;
}
.layout {
  display: grid;
  grid-template-columns: minmax(0, 1fr) 380px;
  gap: 16px;
  align-items: start;
}
.tracking {
  padding: 0;
  overflow: hidden;
}
.tracking-head {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 12px;
  padding: 16px 20px;
  background: var(--color-primary);
  color: #fff;
}
.light {
  color: #a9c6d8;
}
.speed {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  margin-left: auto;
  padding: 6px 10px;
  border-radius: var(--radius);
  background: rgb(255 255 255 / 0.1);
}
.map {
  background: var(--color-surface-alt);
}
.map svg {
  display: block;
  width: 100%;
}
.map text {
  font-size: 11px;
  font-weight: 600;
  fill: var(--color-primary);
}
.facts {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(220px, 1fr));
  gap: 12px;
  margin: 0;
  padding: 20px;
}
.facts dd {
  margin: 4px 0 0;
  font-weight: 600;
  color: var(--color-primary);
}
.payment,
.pod {
  display: grid;
  gap: 12px;
}
.row {
  display: flex;
  flex-wrap: wrap;
  justify-content: space-between;
  align-items: center;
  gap: 8px;
}
.photos {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 8px;
}
.photo {
  display: grid;
  place-items: center;
  gap: 4px;
  aspect-ratio: 1;
  border-radius: var(--radius);
  background: var(--color-surface-alt);
  color: var(--color-text-muted);
  text-align: center;
  padding: 6px;
}
.photo.add {
  border: 1px dashed var(--color-border-strong);
  font: inherit;
  color: var(--color-primary-light);
  cursor: pointer;
}
.seal-row {
  display: flex;
  align-items: center;
  gap: 12px;
}
.signature {
  display: grid;
  gap: 8px;
}
.problem {
  display: flex;
  flex-wrap: wrap;
  justify-content: space-between;
  align-items: center;
  gap: 12px;
}

@media (max-width: 960px) {
  .layout {
    grid-template-columns: 1fr;
  }
}
@media (max-width: 640px) {
  .timeline {
    grid-template-columns: 1fr;
    justify-items: start;
  }
  .timeline li {
    grid-template-columns: 36px 1fr;
    justify-items: start;
    text-align: left;
    column-gap: 12px;
  }
  .timeline li .step-dot {
    grid-row: span 2;
  }
  .timeline li:not(:last-child)::after {
    display: none;
  }
}
</style>
