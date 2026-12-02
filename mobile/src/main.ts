import '@web/assets/main.css'
import './assets/app.css'

import { createApp } from 'vue'
import { createPinia } from 'pinia'

import App from './App.vue'
import router from './router'
import { configureApiAuth } from '@web/api/client'
import { authEnabled, getFreshToken, initializeAuth, logout } from './auth/oidc'
import { startProofSync } from './offline/proof-sync'

configureApiAuth({
  enabled: authEnabled,
  getToken: getFreshToken,
  onUnauthorized: () => void logout(false),
})

const app = createApp(App)

app.use(createPinia())
app.use(router)

void initializeAuth(router)
// Pruebas de recogida y entrega guardadas sin cobertura: se envían al recuperarla
void startProofSync()

app.mount('#app')
