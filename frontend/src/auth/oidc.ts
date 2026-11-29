/**
 * Login OIDC (flujo authorization code + PKCE, sin librerías) contra Amazon Cognito o, en
 * desarrollo, Keycloak. Detalle y configuración en docs/autenticacion.md.
 *
 * Si no se definen VITE_AUTH_URL y VITE_AUTH_CLIENT_ID, la autenticación está desactivada y la
 * web funciona como hasta ahora contra el backend con el perfil `local`.
 *
 * Se comparte con la app del conductor (mobile/): solo imports relativos.
 */

const env = import.meta.env
const baseUrl = (env.VITE_AUTH_URL ?? '').replace(/\/$/, '')
const clientId = env.VITE_AUTH_CLIENT_ID ?? ''
const provider = env.VITE_AUTH_PROVIDER === 'keycloak' ? 'keycloak' : 'cognito'

export const authEnabled = Boolean(baseUrl && clientId)

/** Rutas de cada proveedor: dominio del login de Cognito o URL del realm de Keycloak. */
const endpoints =
  provider === 'keycloak'
    ? {
        authorize: `${baseUrl}/protocol/openid-connect/auth`,
        signup: `${baseUrl}/protocol/openid-connect/registrations`,
        token: `${baseUrl}/protocol/openid-connect/token`,
        logout: `${baseUrl}/protocol/openid-connect/logout`,
      }
    : {
        authorize: `${baseUrl}/oauth2/authorize`,
        signup: `${baseUrl}/signup`,
        token: `${baseUrl}/oauth2/token`,
        logout: `${baseUrl}/logout`,
      }

const TOKENS_KEY = 'juncan.auth'
const PENDING_KEY = 'juncan.auth.pending'
/** Margen para renovar el token antes de que caduque. */
const REFRESH_MARGIN_MS = 60_000

export interface Tokens {
  idToken: string
  accessToken: string
  refreshToken: string | null
  /** Epoch en ms. */
  expiresAt: number
}

interface Pending {
  state: string
  verifier: string
  returnTo: string
}

export interface AuthUser {
  sub: string
  email: string | null
  name: string | null
}

function redirectUri(): string {
  return env.VITE_AUTH_REDIRECT_URI ?? `${window.location.origin}/auth/callback`
}

function read<T>(storage: Storage, key: string): T | null {
  try {
    const raw = storage.getItem(key)
    return raw ? (JSON.parse(raw) as T) : null
  } catch {
    return null
  }
}

function write(storage: Storage, key: string, value: unknown) {
  try {
    if (value === null) storage.removeItem(key)
    else storage.setItem(key, JSON.stringify(value))
  } catch {
    // almacenamiento no disponible (modo privado): la sesión dura lo que la pestaña
  }
}

function base64Url(bytes: Uint8Array): string {
  let binary = ''
  for (const b of bytes) binary += String.fromCharCode(b)
  return btoa(binary).replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/, '')
}

function randomString(bytes = 32): string {
  return base64Url(crypto.getRandomValues(new Uint8Array(bytes)))
}

export async function pkceChallenge(verifier: string): Promise<string> {
  const digest = await crypto.subtle.digest('SHA-256', new TextEncoder().encode(verifier))
  return base64Url(new Uint8Array(digest))
}

/** Datos del usuario leídos del token de ID (sin verificar: la API es quien lo valida). */
export function decodeIdToken(idToken: string): AuthUser | null {
  try {
    const payload = idToken.split('.')[1]!.replace(/-/g, '+').replace(/_/g, '/')
    const json = JSON.parse(
      decodeURIComponent(
        Array.from(atob(payload), (c) => '%' + c.charCodeAt(0).toString(16).padStart(2, '0')).join(
          '',
        ),
      ),
    )
    return { sub: json.sub, email: json.email ?? null, name: json.name ?? null }
  } catch {
    return null
  }
}

export function storedTokens(): Tokens | null {
  return read<Tokens>(localStorage, TOKENS_KEY)
}

export function isLoggedIn(): boolean {
  return storedTokens() !== null
}

export function currentUser(): AuthUser | null {
  const tokens = storedTokens()
  return tokens ? decodeIdToken(tokens.idToken) : null
}

/** Lleva al login (o al registro) del proveedor; al volver se abre `returnTo`. */
export async function startLogin(mode: 'login' | 'signup' = 'login', returnTo = '/') {
  const pending: Pending = { state: randomString(16), verifier: randomString(48), returnTo }
  write(sessionStorage, PENDING_KEY, pending)
  const params = new URLSearchParams({
    response_type: 'code',
    client_id: clientId,
    redirect_uri: redirectUri(),
    scope: 'openid email profile',
    state: pending.state,
    code_challenge: await pkceChallenge(pending.verifier),
    code_challenge_method: 'S256',
  })
  window.location.assign(`${mode === 'signup' ? endpoints.signup : endpoints.authorize}?${params}`)
}

async function tokenRequest(body: Record<string, string>): Promise<Tokens> {
  const response = await fetch(endpoints.token, {
    method: 'POST',
    headers: { 'Content-Type': 'application/x-www-form-urlencoded' },
    body: new URLSearchParams({ client_id: clientId, ...body }),
  })
  if (!response.ok) throw new Error('El proveedor de identidad ha rechazado el inicio de sesión')
  const data = await response.json()
  return {
    idToken: data.id_token,
    accessToken: data.access_token,
    refreshToken: data.refresh_token ?? body.refresh_token ?? null,
    expiresAt: Date.now() + data.expires_in * 1000,
  }
}

/** Procesa la vuelta del login (`/auth/callback?code=…&state=…`) y devuelve adónde ir. */
export async function handleCallback(search: string): Promise<string> {
  const params = new URLSearchParams(search)
  const pending = read<Pending>(sessionStorage, PENDING_KEY)
  write(sessionStorage, PENDING_KEY, null)
  const error = params.get('error_description') ?? params.get('error')
  if (error) throw new Error(error)
  const code = params.get('code')
  if (!code || !pending || params.get('state') !== pending.state) {
    throw new Error('La respuesta del inicio de sesión no es válida; vuelve a intentarlo')
  }
  const tokens = await tokenRequest({
    grant_type: 'authorization_code',
    code,
    redirect_uri: redirectUri(),
    code_verifier: pending.verifier,
  })
  write(localStorage, TOKENS_KEY, tokens)
  return pending.returnTo
}

let refreshing: Promise<Tokens | null> | null = null

/** Token de ID vigente (lo renueva si está a punto de caducar) o `null` si no hay sesión. */
export async function getIdToken(): Promise<string | null> {
  const tokens = storedTokens()
  if (!tokens) return null
  if (tokens.expiresAt - REFRESH_MARGIN_MS > Date.now()) return tokens.idToken
  if (!tokens.refreshToken) {
    clearSession()
    return null
  }
  refreshing ??= tokenRequest({ grant_type: 'refresh_token', refresh_token: tokens.refreshToken })
    .then((fresh) => {
      write(localStorage, TOKENS_KEY, fresh)
      return fresh
    })
    .catch(() => {
      clearSession()
      return null
    })
    .finally(() => {
      refreshing = null
    })
  return (await refreshing)?.idToken ?? null
}

export function clearSession() {
  write(localStorage, TOKENS_KEY, null)
}

/** Cierra la sesión en la web y en el proveedor. */
export function logout() {
  const idToken = storedTokens()?.idToken
  clearSession()
  const back = `${window.location.origin}/`
  const params =
    provider === 'keycloak'
      ? new URLSearchParams({
          client_id: clientId,
          post_logout_redirect_uri: back,
          ...(idToken ? { id_token_hint: idToken } : {}),
        })
      : new URLSearchParams({ client_id: clientId, logout_uri: back })
  window.location.assign(`${endpoints.logout}?${params}`)
}
