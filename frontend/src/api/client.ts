/** Cliente HTTP mínimo para la API. Los errores llegan como RFC 9457 (problem+json). */
import { authEnabled, clearSession, getIdToken, startLogin } from '../auth/cognito'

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
 * Con Cognito activo (ver auth/cognito.ts) cada petición lleva el token de ID; si la API
 * responde 401, la sesión ha caducado: se borra y se vuelve al login.
 */
export async function request<T>(path: string, init: RequestInit = {}): Promise<T> {
  const token = authEnabled ? await getIdToken() : null
  const response = await fetch(BASE_URL + path, {
    ...init,
    headers: {
      'Content-Type': 'application/json',
      ...(token ? { Authorization: `Bearer ${token}` } : {}),
      ...init.headers,
    },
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
