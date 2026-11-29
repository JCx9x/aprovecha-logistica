/// <reference types="vite/client" />

interface ImportMetaEnv {
  readonly VITE_API_BASE_URL?: string
  /** Dominio del login de Cognito, p. ej. https://juncan-pruebas.auth.eu-west-3.amazoncognito.com */
  readonly VITE_COGNITO_DOMAIN?: string
  readonly VITE_COGNITO_CLIENT_ID?: string
  /** Por defecto `<origen>/auth/callback`. */
  readonly VITE_COGNITO_REDIRECT_URI?: string
}
