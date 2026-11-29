<script setup lang="ts">
import { RouterView } from 'vue-router'
</script>

<template>
  <header class="topbar">Mi viaje</header>
  <main class="container">
    <RouterView />
  </main>
</template>

<style scoped>
.topbar {
  background: var(--color-primary);
  color: #fff;
  font-weight: 600;
  padding: 16px;
}
.container {
  padding: 16px;
  display: grid;
  gap: 16px;
}
</style>
