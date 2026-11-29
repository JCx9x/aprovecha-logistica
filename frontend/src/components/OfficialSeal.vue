<script setup lang="ts">
/**
 * Sello oficial de JunCan («Expedición certificada & e-CMR», diseñado en Stitch). Decorativo:
 * acompaña a la prueba de entrega; el estado real lo da el texto de al lado.
 * Se comparte con la app del conductor (mobile/): solo imports relativos.
 */
import seal from '../assets/brand/juncan-sello.svg'

withDefaults(defineProps<{ size?: number }>(), { size: 88 })
</script>

<template>
  <img
    class="official-seal"
    :src="seal"
    :width="size"
    :height="size"
    alt="Sello JunCan: expedición certificada y e-CMR"
  />
</template>

<style scoped>
.official-seal {
  display: block;
  flex-shrink: 0;
}
</style>
