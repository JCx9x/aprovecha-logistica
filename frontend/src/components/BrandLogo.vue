<script setup lang="ts">
/**
 * Marca de JunCan (sello «JC» diseñado en Stitch, docs/diseno/marca/) con el nombre al lado.
 * Se comparte con la app del conductor (mobile/): solo imports relativos.
 */
import mark from '../assets/brand/juncan-mark.svg'

withDefaults(defineProps<{ size?: number; showName?: boolean }>(), {
  size: 36,
  showName: true,
})
</script>

<template>
  <span class="brand-logo">
    <img :src="mark" :width="size" :height="size" :alt="showName ? '' : 'JunCan'" />
    <span v-if="showName" class="brand-name">JunCan</span>
  </span>
</template>

<style scoped>
.brand-logo {
  display: inline-flex;
  align-items: center;
  gap: 10px;
}
.brand-logo img {
  display: block;
  flex-shrink: 0;
}
.brand-name {
  font-weight: 700;
  font-size: 18px;
  letter-spacing: -0.01em;
}
</style>
