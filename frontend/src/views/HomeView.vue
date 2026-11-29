<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { RouterLink } from 'vue-router'
import AppIcon from '@/components/AppIcon.vue'
import CapacityBar from '@/components/CapacityBar.vue'
import OpportunityCard from '@/components/OpportunityCard.vue'
import TrailerGrid from '@/components/TrailerGrid.vue'
import { activeTrip, opportunities, TRAILER_PALLETS, trailerSlots } from '@/demo/data'
import { formatKg } from '@/utils/format'

const apiStatus = ref<'cargando' | 'UP' | 'sin conexión'>('cargando')

onMounted(async () => {
  try {
    const res = await fetch('/actuator/health')
    apiStatus.value = res.ok ? 'UP' : 'sin conexión'
  } catch {
    apiStatus.value = 'sin conexión'
  }
})

const sort = ref<'price' | 'detour'>('price')
const sortedOpportunities = computed(() =>
  [...opportunities].sort((a, b) =>
    sort.value === 'price' ? b.priceCents - a.priceCents : a.detourM - b.detourM,
  ),
)

const trip = activeTrip
const minFree = Math.min(...trip.legs.map((l) => l.freePallets))
const minFreeKg = Math.min(...trip.legs.map((l) => l.freeKg))
const stops = [trip.legs[0]!.from, ...trip.legs.map((l) => l.to)]
</script>

<template>
  <section class="card hero">
    <div>
      <p class="eyebrow"><AppIcon name="truck" :size="14" /> Centro de control de tráfico</p>
      <h1>Panel de aprovechamiento logístico</h1>
      <p class="muted">Gestiona tu capacidad libre, optimiza rutas y reduce kilómetros en vacío.</p>
    </div>
    <dl class="kpis panel">
      <div>
        <dt class="muted small">Aprovechamiento medio</dt>
        <dd>78,4 %</dd>
      </div>
      <div>
        <dt class="muted small">Espacio recuperado</dt>
        <dd>32 palés</dd>
      </div>
    </dl>
  </section>

  <section class="actions">
    <article class="card action">
      <div class="action-head">
        <p class="eyebrow">
          Transportista / flota <span class="badge badge-free badge-dot">Capacidad libre</span>
        </p>
        <span class="action-icon"><AppIcon name="truck" :size="22" /></span>
      </div>
      <h2>Voy a realizar un viaje</h2>
      <p class="muted">
        Publica tus plazas libres por tramo (palés, kg y m³) y rentabiliza el retorno o trayecto.
      </p>
      <div class="action-foot">
        <span class="muted small"><AppIcon name="check-circle" :size="14" /> Sin coste fijo</span>
        <RouterLink to="/viajes/nuevo" class="btn btn-primary">
          Publicar viaje <AppIcon name="arrow-right" :size="16" />
        </RouterLink>
      </div>
    </article>
    <article class="card action">
      <div class="action-head">
        <p class="eyebrow">
          Cargador / fábrica <span class="badge badge-info">Encuentra hueco</span>
        </p>
        <span class="action-icon"><AppIcon name="package" :size="22" /></span>
      </div>
      <h2>Necesito transportar</h2>
      <p class="muted">
        Publica tu carga y encuentra camiones con hueco a tarifa justa de aprovechamiento directo.
      </p>
      <div class="action-foot">
        <span class="muted small"
          ><AppIcon name="check-circle" :size="14" /> Más barato que un flete completo</span
        >
        <RouterLink to="/envios/nuevo" class="btn btn-dark">
          Publicar mercancía <AppIcon name="plus" :size="16" />
        </RouterLink>
      </div>
    </article>
  </section>

  <div class="layout">
    <section class="stack" aria-labelledby="opps-title">
      <div class="list-head card">
        <div>
          <h2 id="opps-title">
            Oportunidades en tu ruta
            <span class="badge badge-free">{{ opportunities.length }} cargas compatibles hoy</span>
          </h2>
          <p class="muted small">
            Mercancías paletizadas que encajan en los tramos y capacidad libre de tu flota.
          </p>
        </div>
        <div class="segmented" role="group" aria-label="Ordenar oportunidades">
          <button :aria-pressed="sort === 'price'" @click="sort = 'price'">Más rentables</button>
          <button :aria-pressed="sort === 'detour'" @click="sort = 'detour'">Menor desvío</button>
        </div>
      </div>
      <OpportunityCard v-for="o in sortedOpportunities" :key="o.id" :opportunity="o" />
    </section>

    <aside class="stack">
      <section class="card trip">
        <div class="trip-head">
          <div>
            <p class="small">
              <span class="badge badge-info badge-dot">En curso</span>
              <span class="muted"> Viaje #{{ trip.ref }}</span>
            </p>
            <h2>Mi viaje activo</h2>
            <p class="small strong link-color">{{ trip.vehicle }} · {{ trip.plate }}</p>
          </div>
          <span class="action-icon"><AppIcon name="truck" :size="20" /></span>
        </div>
        <div class="panel small">
          <span class="muted">Ruta planificada:</span>
          <p class="strong">{{ stops.join(' › ') }}</p>
        </div>
        <TrailerGrid :slots="trailerSlots" compact />
        <p class="eyebrow">Capacidad por tramos ({{ TRAILER_PALLETS }} palés)</p>
        <CapacityBar
          v-for="(leg, i) in trip.legs"
          :key="leg.from"
          :label="`${i + 1}. ${leg.from} → ${leg.to}`"
          :free="leg.freePallets"
          :total="TRAILER_PALLETS"
        />
        <div class="panel trip-totals">
          <div>
            <span class="muted small">Hueco mín. garantizado</span>
            <strong>{{ minFree }} palés</strong>
          </div>
          <div>
            <span class="muted small">Peso máx. disponible</span>
            <strong>{{ formatKg(minFreeKg) }}</strong>
          </div>
        </div>
        <div class="next-stop small">
          <AppIcon name="navigation" :size="18" />
          <div>
            <p class="eyebrow">Siguiente hito</p>
            <p class="strong">Próxima parada: {{ trip.legs[0]!.to }}</p>
            <p class="muted">Llegada estimada hoy a las 16:45 h</p>
          </div>
        </div>
        <div class="trip-actions">
          <RouterLink to="/viajes/demo" class="btn">
            <AppIcon name="map-pin" :size="16" /> Ver detalle
          </RouterLink>
          <RouterLink to="/mapa" class="btn btn-secondary">
            <AppIcon name="map" :size="16" /> Ver en mapa
          </RouterLink>
        </div>
      </section>
    </aside>
  </div>

  <section class="shortcuts">
    <RouterLink to="/empresas" class="card shortcut">
      <AppIcon name="route" :size="22" />
      <div>
        <h3>Rutas guardadas</h3>
        <p class="muted small">Tus corredores frecuentes con alertas de carga.</p>
      </div>
    </RouterLink>
    <RouterLink to="/empresas" class="card shortcut">
      <AppIcon name="truck" :size="22" />
      <div>
        <h3>Vehículos guardados</h3>
        <p class="muted small">Tráileres registrados con ficha técnica y capacidad.</p>
      </div>
    </RouterLink>
    <div class="card shortcut">
      <AppIcon name="file" :size="22" />
      <div>
        <h3>Albaranes y facturación</h3>
        <p class="muted small">Portes completados y e-CMR firmados. Próximamente.</p>
      </div>
    </div>
  </section>

  <p class="muted small status">
    Estado de la API: <strong>{{ apiStatus }}</strong>
  </p>
</template>

<style scoped>
.hero {
  display: flex;
  flex-wrap: wrap;
  justify-content: space-between;
  align-items: center;
  gap: 16px;
  margin-bottom: 16px;
}
.hero h1 {
  margin: 6px 0 4px;
}
.eyebrow {
  display: flex;
  align-items: center;
  gap: 6px;
  flex-wrap: wrap;
}
.kpis {
  display: flex;
  gap: 24px;
  margin: 0;
}
.kpis dd {
  margin: 0;
  font-size: 20px;
  font-weight: 700;
  color: var(--color-primary);
}
.actions {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(300px, 1fr));
  gap: 16px;
  margin-bottom: 16px;
}
.action {
  display: grid;
  gap: 8px;
}
.action-head {
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
}
.action-icon {
  display: inline-grid;
  place-items: center;
  width: 40px;
  height: 40px;
  border-radius: var(--radius);
  background: var(--color-surface-alt);
  color: var(--color-primary);
}
.action-foot {
  display: flex;
  flex-wrap: wrap;
  justify-content: space-between;
  align-items: center;
  gap: 8px;
  margin-top: 16px;
}
.layout {
  display: grid;
  grid-template-columns: minmax(0, 1fr) 340px;
  gap: 16px;
  align-items: start;
}
.list-head {
  display: flex;
  flex-wrap: wrap;
  justify-content: space-between;
  align-items: center;
  gap: 12px;
  padding: 16px 20px;
}
.list-head h2 {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
  font-size: 18px;
}
.trip {
  display: grid;
  gap: 14px;
}
.trip-head {
  display: flex;
  justify-content: space-between;
}
.link-color {
  color: var(--color-primary-light);
}
.trip-totals {
  display: grid;
  grid-template-columns: 1fr 1fr;
  text-align: center;
}
.trip-totals > div {
  display: grid;
}
.trip-totals strong {
  font-size: 18px;
  color: var(--color-primary);
}
.next-stop {
  display: flex;
  gap: 12px;
  padding: 12px;
  border-radius: var(--radius);
  background: var(--color-primary-soft);
  color: var(--color-primary);
}
.trip-actions {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 8px;
}
.shortcuts {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(240px, 1fr));
  gap: 16px;
  margin-top: 24px;
}
.shortcut {
  display: flex;
  gap: 12px;
  color: var(--color-primary);
  text-decoration: none;
}
a.shortcut:hover {
  border-color: var(--color-primary-light);
}
.status {
  margin-top: 16px;
}

@media (max-width: 960px) {
  .layout {
    grid-template-columns: 1fr;
  }
}

/* Móvil: como en la maqueta móvil, primero el viaje activo y luego las oportunidades. */
@media (max-width: 768px) {
  .layout > aside {
    order: -1;
  }
  .hero {
    padding: 16px;
  }
  .hero h1 {
    font-size: 22px;
  }
}
</style>
