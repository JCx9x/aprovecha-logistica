import { fileURLToPath, URL } from 'node:url'

import { defineConfig, searchForWorkspaceRoot } from 'vite'
import vue from '@vitejs/plugin-vue'
import vueDevTools from 'vite-plugin-vue-devtools'

// Código compartido con la web (cliente de API, componentes, estilos): ../frontend/src.
const webSrc = fileURLToPath(new URL('../frontend/src', import.meta.url))

// Backend al que se reenvían /api y /actuator en `npm run dev` (navegador).
const apiTarget = process.env.API_PROXY_TARGET ?? 'http://localhost:8080'

// https://vite.dev/config/
export default defineConfig({
  plugins: [vue(), vueDevTools()],
  resolve: {
    alias: {
      '@': fileURLToPath(new URL('./src', import.meta.url)),
      '@web': webSrc,
    },
    // Los ficheros de ../frontend/src importan 'vue': que usen la copia de mobile/node_modules
    // y no la de frontend/node_modules (dos copias de Vue rompen la reactividad).
    dedupe: ['vue', 'vue-router', 'pinia'],
  },
  server: {
    proxy: {
      '/api': apiTarget,
      '/actuator': apiTarget,
    },
    fs: {
      allow: [searchForWorkspaceRoot(process.cwd()), webSrc],
    },
  },
})
