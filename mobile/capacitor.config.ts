import type { CapacitorConfig } from '@capacitor/cli'

// Recarga en caliente en el móvil: CAP_SERVER_URL=http://<ip-del-portátil>:5173 npx cap run android
// Solo para desarrollo: nunca se publica una app con `server.url`.
const devServerUrl = process.env.CAP_SERVER_URL

const config: CapacitorConfig = {
  // Identificador en las tiendas: no se puede cambiar tras publicar (ver decisiones abiertas).
  appId: 'es.aprovechalogistica.conductor',
  appName: 'Aprovecha Conductor',
  webDir: 'dist',
  server: devServerUrl ? { url: devServerUrl, cleartext: true } : undefined,
  android: {
    // Evita que Android corte las posiciones a los 5 minutos en segundo plano
    // (requisito de @capacitor-community/background-geolocation).
    useLegacyBridge: true,
  },
  plugins: {
    // fetch() pasa por HTTP nativo: sin CORS y sin el recorte de peticiones del WebView en
    // segundo plano, necesario para enviar posiciones con la pantalla apagada.
    CapacitorHttp: { enabled: true },
    PushNotifications: { presentationOptions: ['badge', 'sound', 'alert'] },
  },
}

export default config
