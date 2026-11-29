/// <reference types="vite/client" />

interface ImportMetaEnv {
  readonly VITE_API_BASE_URL?: string
  /** `cognito` (por defecto) o `keycloak` (desarrollo). */
  readonly VITE_AUTH_PROVIDER?: string
  /**
   * Cognito: dominio del login, p. ej. https://juncan-pruebas.auth.eu-west-3.amazoncognito.com.
   * Keycloak: URL del realm, p. ej. http://localhost:8180/realms/juncan.
   */
  readonly VITE_AUTH_URL?: string
  readonly VITE_AUTH_CLIENT_ID?: string
  /** Por defecto `<origen>/auth/callback`. */
  readonly VITE_AUTH_REDIRECT_URI?: string
}
