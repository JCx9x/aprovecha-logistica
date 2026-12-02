/** Cliente HTTP mínimo para la API. Los errores llegan como RFC 9457 (problem+json). */
import { authEnabled, clearSession, getIdToken, startLogin } from '../auth/oidc'

export interface ApiAuthProvider {
  enabled: boolean
  getToken: () => Promise<string | null>
  onUnauthorized: () => void
}
let configuredAuth: ApiAuthProvider | null = null
export function configureApiAuth(provider: ApiAuthProvider) {
  configuredAuth = provider
}

let legalAcceptanceHandler: (() => void) | null = null
/**
 * Qué hacer cuando la API responde 428 porque faltan por aceptar las condiciones legales vigentes
 * (lo registra el router de la web y el de la app para llevar a la pantalla de aceptación).
 */
export function onLegalAcceptanceRequired(handler: () => void) {
  legalAcceptanceHandler = handler
}

export class ApiError extends Error {
  constructor(
    public readonly status: number,
    message: string,
  ) {
    super(message)
  }
}

const BASE_URL = import.meta.env.VITE_API_BASE_URL ?? ''

/** Token con el que se autentica ahora la API (nulo sin login). Lo usa el chat por WebSocket. */
export async function currentApiToken(): Promise<string | null> {
  const auth = configuredAuth ?? { enabled: authEnabled, getToken: getIdToken }
  return auth.enabled ? await auth.getToken() : null
}

/** URL del WebSocket de la API (`/ws`), en el mismo servidor que la API. */
export function apiWebSocketUrl(): string {
  const base = BASE_URL || window.location.origin
  return base.replace(/^http/, 'ws').replace(/\/$/, '') + '/ws'
}

/**
 * Con el login activo (ver auth/oidc.ts) cada petición lleva el token de ID; si la API
 * responde 401, la sesión ha caducado: se borra y se vuelve al login.
 */
export async function request<T>(path: string, init: RequestInit = {}): Promise<T> {
  const auth = configuredAuth ?? {
    enabled: authEnabled,
    getToken: getIdToken,
    onUnauthorized: () => {
      clearSession()
      void startLogin('login', window.location.pathname + window.location.search)
    },
  }
  const token = auth.enabled ? await auth.getToken() : null
  const headers: Record<string, string> =
    init.headers instanceof Headers
      ? Object.fromEntries(init.headers.entries())
      : Array.isArray(init.headers)
        ? Object.fromEntries(init.headers)
        : { ...init.headers }
  const hasContentType = Object.keys(headers).some((key) => key.toLowerCase() === 'content-type')
  if (!(init.body instanceof FormData) && !hasContentType)
    headers['Content-Type'] = 'application/json'
  if (token) headers.Authorization = `Bearer ${token}`
  const response = await fetch(BASE_URL + path, {
    ...init,
    headers,
  })
  if (response.status === 401 && auth.enabled) {
    auth.onUnauthorized()
    throw new ApiError(401, 'Tu sesión ha caducado; vuelve a iniciar sesión')
  }
  if (response.status === 428) legalAcceptanceHandler?.()
  if (!response.ok) {
    let detail = `Error ${response.status}`
    try {
      const problem = await response.json()
      detail = problem.detail ?? problem.title ?? detail
    } catch {
      // respuesta sin cuerpo JSON
    }
    throw new ApiError(response.status, detail)
  }
  return (response.status === 204 ? undefined : await response.json()) as T
}

/** Descarga un fichero protegido (p. ej. una foto de una prueba de entrega) como `Blob`. */
export async function requestBlob(path: string): Promise<Blob> {
  const token = authEnabled ? await getIdToken() : null
  const response = await fetch(BASE_URL + path, {
    headers: token ? { Authorization: `Bearer ${token}` } : {},
  })
  if (!response.ok) throw new ApiError(response.status, `Error ${response.status}`)
  return response.blob()
}
