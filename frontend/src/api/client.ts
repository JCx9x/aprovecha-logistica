/** Cliente HTTP mínimo para la API. Los errores llegan como RFC 9457 (problem+json). */
import { authEnabled, clearSession, getIdToken, startLogin } from '../auth/oidc'

export class ApiError extends Error {
  constructor(
    public readonly status: number,
    message: string,
  ) {
    super(message)
  }
}

const BASE_URL = import.meta.env.VITE_API_BASE_URL ?? ''

/**
 * Con el login activo (ver auth/oidc.ts) cada petición lleva el token de ID; si la API
 * responde 401, la sesión ha caducado: se borra y se vuelve al login.
 */
export async function request<T>(path: string, init: RequestInit = {}): Promise<T> {
  const token = authEnabled ? await getIdToken() : null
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
  if (response.status === 401 && authEnabled) {
    clearSession()
    void startLogin('login', window.location.pathname + window.location.search)
    throw new ApiError(401, 'Tu sesión ha caducado; vuelve a iniciar sesión')
  }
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
