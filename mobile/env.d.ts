/// <reference types="vite/client" />

interface ImportMetaEnv {
  /** Base de la API (absoluta en la app nativa, p. ej. https://api.example.com). */
  readonly VITE_API_BASE_URL?: string
  /** 'true' cuando Firebase (Android) y APNs (iOS) están configurados. */
  readonly VITE_PUSH_ENABLED?: string
}
