<script setup lang="ts">
/**
 * Planta del semirremolque como cuadrícula de posiciones de palé (3 por fila), de cabina a
 * puertas. Verde = libre, gris = ocupado. En horizontal si cabe; en contenedores estrechos
 * (móvil, app del conductor) se dibuja en vertical, como en las maquetas móviles.
 *
 * Se comparte con la app del conductor (mobile/): solo imports relativos.
 */
export interface TrailerSlot {
  n: number
  /** Referencia de la carga que ocupa la posición, o null si está libre. */
  load: string | null
}

withDefaults(defineProps<{ slots: TrailerSlot[]; compact?: boolean }>(), { compact: false })
</script>

<template>
  <div class="trailer-box" :class="{ compact }">
    <div class="trailer-wrap">
      <div class="cab" aria-hidden="true">Cabina</div>
      <ol class="trailer" aria-label="Posiciones de palé del tráiler, de cabina a puertas">
        <li
          v-for="s in slots"
          :key="s.n"
          class="slot"
          :class="s.load ? 'occ' : 'free'"
          :aria-label="`Posición ${s.n}: ${s.load ? `ocupada (${s.load})` : 'libre'}`"
        >
          <span class="slot-n">{{ compact ? s.n : `#${s.n}` }}</span>
          <span v-if="!compact" class="slot-label">{{ s.load ?? 'Libre' }}</span>
        </li>
      </ol>
      <div class="doors" aria-hidden="true">Puertas</div>
    </div>
  </div>
</template>

<style scoped>
.trailer-box {
  container-type: inline-size;
}
.trailer-wrap {
  display: grid;
  grid-template-columns: 40px minmax(0, 1fr) 40px;
  gap: 8px;
  align-items: stretch;
  padding: 16px;
  border-radius: var(--radius);
  background: var(--color-surface-alt);
}
.cab,
.doors {
  display: grid;
  place-items: center;
  writing-mode: vertical-rl;
  transform: rotate(180deg);
  border-radius: var(--radius);
  font-size: 11px;
  font-weight: 700;
  letter-spacing: 0.08em;
  text-transform: uppercase;
}
.cab {
  background: var(--color-primary);
  color: #fff;
}
.doors {
  background: var(--color-surface);
  color: var(--color-text-muted);
  border: 1px solid var(--color-border);
}
.trailer {
  display: grid;
  grid-template-rows: repeat(3, 1fr);
  grid-auto-flow: column;
  grid-auto-columns: minmax(0, 1fr);
  gap: 6px;
  list-style: none;
  margin: 0;
  padding: 10px;
  border: 1px solid var(--color-border-strong);
  border-radius: var(--radius);
  background: var(--color-surface);
}
.slot {
  display: grid;
  gap: 2px;
  padding: 6px;
  border-radius: 6px;
  font-size: 11px;
  color: #fff;
  min-height: 52px;
  overflow: hidden;
  white-space: nowrap;
}
.slot.occ {
  background: var(--color-occupied);
}
.slot.free {
  background: var(--color-free);
  font-weight: 700;
}
.slot-n {
  opacity: 0.9;
}

.compact .trailer-wrap {
  grid-template-columns: 18px minmax(0, 1fr) 18px;
  gap: 4px;
  padding: 6px;
}
/* En compacto no caben los rótulos: la cabina queda como franja oscura a la izquierda. */
.compact .cab,
.compact .doors {
  font-size: 0;
}
.compact .trailer {
  gap: 3px;
  padding: 4px;
}
.compact .slot {
  min-height: 0;
  padding: 3px 0;
  place-items: center;
  font-size: 10px;
  font-weight: 600;
}

/* Estrecho: cabina arriba, puertas abajo y 3 posiciones por fila. */
@container (max-width: 560px) {
  .trailer-box:not(.compact) .trailer-wrap {
    grid-template-columns: 1fr;
    grid-template-rows: 32px auto 32px;
  }
  .trailer-box:not(.compact) .cab,
  .trailer-box:not(.compact) .doors {
    writing-mode: horizontal-tb;
    transform: none;
  }
  .trailer-box:not(.compact) .trailer {
    grid-template-rows: none;
    grid-template-columns: repeat(3, 1fr);
    grid-auto-flow: row;
  }
  .trailer-box:not(.compact) .slot {
    min-height: 40px;
    grid-template-columns: auto 1fr;
    align-items: center;
    text-align: right;
  }
}
</style>
