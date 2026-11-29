/** Cliente HTTP mínimo para la API. Los errores llegan como RFC 9457 (problem+json). */
export class ApiError extends Error {
  constructor(
    public readonly status: number,
    message: string,
  ) {
    super(message)
  }
}

const BASE_URL = import.meta.env.VITE_API_BASE_URL ?? ''

// TODO(INF): cuando exista Cognito, añadir aquí la cabecera Authorization con el token.
export async function request<T>(path: string, init: RequestInit = {}): Promise<T> {
  const response = await fetch(BASE_URL + path, {
    ...init,
    headers: { 'Content-Type': 'application/json', ...init.headers },
  })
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
