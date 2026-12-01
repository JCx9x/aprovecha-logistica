import { fileURLToPath, URL } from 'node:url'

import { defineConfig } from 'vite'
import vue from '@vitejs/plugin-vue'
import vueDevTools from 'vite-plugin-vue-devtools'

// Backend al que se reenvían /api y /actuator en desarrollo (en Docker: http://backend:8080).
const apiTarget = process.env.API_PROXY_TARGET ?? 'http://localhost:8080'

// https://vite.dev/config/
export default defineConfig({
  plugins: [vue(), vueDevTools()],
  resolve: {
    alias: {
      '@': fileURLToPath(new URL('./src', import.meta.url)),
    },
  },
  server: {
    // En desarrollo, las llamadas a la API se reenvían al backend Spring Boot.
    proxy: {
      '/api': apiTarget,
      '/actuator': apiTarget,
      // Chat en tiempo real (STOMP sobre WebSocket)
      '/ws': { target: apiTarget, ws: true },
    },
    // En Docker (volumen montado) los cambios se detectan por sondeo.
    watch: process.env.CHOKIDAR_USEPOLLING ? { usePolling: true } : undefined,
  },
})
