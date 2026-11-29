<script setup lang="ts">
import { RouterLink, RouterView } from 'vue-router'
</script>

<template>
  <header class="topbar">
    <div class="topbar-inner">
      <RouterLink to="/" class="brand">[Nombre]</RouterLink>
      <nav>
        <RouterLink to="/">Inicio</RouterLink>
        <RouterLink to="/empresas">Empresas y vehículos</RouterLink>
      </nav>
    </div>
  </header>
  <main class="container">
    <RouterView />
  </main>
</template>

<style scoped>
.topbar {
  background: var(--color-primary);
  color: #fff;
}
.topbar-inner,
.container {
  max-width: 1200px;
  margin: 0 auto;
  padding: 0 16px;
}
.topbar-inner {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  min-height: 56px;
  flex-wrap: wrap;
}
.brand {
  color: #fff;
  font-weight: 700;
  font-size: 1.15rem;
  text-decoration: none;
}
nav {
  display: flex;
  gap: 16px;
}
nav a {
  color: #cfe3ec;
  text-decoration: none;
  font-weight: 500;
}
nav a.router-link-exact-active {
  color: #fff;
  border-bottom: 2px solid var(--color-accent);
}
.container {
  padding-top: 24px;
  padding-bottom: 48px;
}
</style>
