import '@web/assets/main.css'
import './assets/app.css'

import { createApp } from 'vue'
import { createPinia } from 'pinia'

import App from './App.vue'
import router from './router'
import { configureApiAuth } from '@web/api/client'
import { authEnabled, getFreshToken, initializeAuth, logout } from './auth/oidc'

configureApiAuth({
  enabled: authEnabled,
  getToken: getFreshToken,
  onUnauthorized: () => void logout(false),
})

const app = createApp(App)

app.use(createPinia())
app.use(router)

void initializeAuth(router)

app.mount('#app')
