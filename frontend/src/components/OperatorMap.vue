<script setup lang="ts">
/**
 * Mapa esquemático del backoffice (E5-1): viajes (línea por sus paradas) y mercancías (flecha de
 * recogida a entrega) sobre la península en proyección equirrectangular. Sin teselas: los mapas
 * de verdad llegan con Amazon Location (E6-1). Pulsar un elemento lo selecciona.
 */
import { computed } from 'vue'
import type { OperatorShipment, OperatorTrip } from '../api/backoffice'
import type { GeoPoint } from '../api/trips'

const props = defineProps<{
  trips: OperatorTrip[]
  shipments: OperatorShipment[]
  selectedTrip: string | null
  selectedShipment: string | null
}>()
const emit = defineEmits<{ 'select-trip': [id: string]; 'select-shipment': [id: string] }>()

// Península y Baleares
const WEST = -9.6
const EAST = 4.4
const NORTH = 43.9
const SOUTH = 35.9
const W = 600
const H = Math.round((W * (NORTH - SOUTH)) / ((EAST - WEST) * Math.cos((40 * Math.PI) / 180)))

const x = (p: GeoPoint) => ((p.lon - WEST) / (EAST - WEST)) * W
const y = (p: GeoPoint) => ((NORTH - p.lat) / (NORTH - SOUTH)) * H
const path = (points: GeoPoint[]) =>
  points.map((p, i) => `${i ? 'L' : 'M'}${x(p).toFixed(1)} ${y(p).toFixed(1)}`).join(' ')

const tripPaths = computed(() =>
  props.trips.map((t) => ({ id: t.id, d: path(t.stops.map((s) => s.location)), title: label(t) })),
)
const shipmentPaths = computed(() =>
  props.shipments.map((s) => ({
    id: s.id,
    d: path([s.pickupLocation, s.dropoffLocation]),
    title: `${s.pickupAddress} → ${s.dropoffAddress} · ${s.totalPositions} palés`,
  })),
)
const grid = computed(() => {
  const lines: string[] = []
  for (let lon = -8; lon <= 4; lon += 2)
    lines.push(
      path([
        { lat: NORTH, lon },
        { lat: SOUTH, lon },
      ]),
    )
  for (let lat = 36; lat <= 43; lat += 1)
    lines.push(
      path([
        { lat, lon: WEST },
        { lat, lon: EAST },
      ]),
    )
  return lines
})

function label(t: OperatorTrip) {
  return `${t.originAddress ?? ''} → ${t.destinationAddress ?? ''} · ${t.minFreePositions} posiciones libres`
}
</script>

<template>
  <svg class="map" :viewBox="`0 0 ${W} ${H}`" role="img" aria-label="Mapa de viajes y mercancías">
    <defs>
      <marker
        id="arrow"
        viewBox="0 0 10 10"
        refX="9"
        refY="5"
        markerWidth="6"
        markerHeight="6"
        orient="auto"
      >
        <path d="M0 0 10 5 0 10z" fill="var(--color-text-muted)" />
      </marker>
    </defs>
    <path v-for="(d, i) in grid" :key="i" :d="d" class="grid" />
    <g
      v-for="t in tripPaths"
      :key="t.id"
      class="trip"
      :class="{ selected: t.id === selectedTrip }"
      @click="emit('select-trip', t.id)"
    >
      <title>{{ t.title }}</title>
      <path :d="t.d" />
    </g>
    <g
      v-for="s in shipmentPaths"
      :key="s.id"
      class="shipment"
      :class="{ selected: s.id === selectedShipment }"
      @click="emit('select-shipment', s.id)"
    >
      <title>{{ s.title }}</title>
      <path :d="s.d" marker-end="url(#arrow)" />
    </g>
  </svg>
</template>

<style scoped>
.map {
  display: block;
  width: 100%;
  background: var(--color-surface-alt);
  border-radius: var(--radius);
}
.grid {
  stroke: var(--color-border);
  stroke-width: 1;
  fill: none;
}
.trip path,
.shipment path {
  fill: none;
  stroke-linecap: round;
  stroke-linejoin: round;
  cursor: pointer;
}
.trip path {
  stroke: var(--color-primary-light);
  stroke-width: 3;
  opacity: 0.7;
}
.shipment path {
  stroke: var(--color-text-muted);
  stroke-width: 2;
  stroke-dasharray: 6 4;
}
.trip.selected path {
  stroke: var(--color-primary);
  stroke-width: 6;
  opacity: 1;
}
.shipment.selected path {
  stroke: var(--color-text);
  stroke-width: 4;
}
</style>
