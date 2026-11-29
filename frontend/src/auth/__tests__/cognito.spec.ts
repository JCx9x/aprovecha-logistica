import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'

// La configuración de Cognito se lee al cargar el módulo: se importa después de fijar el entorno.
async function loadAuth() {
  vi.resetModules()
  vi.stubEnv('VITE_COGNITO_DOMAIN', 'https://juncan.auth.eu-west-3.amazoncognito.com')
  vi.stubEnv('VITE_COGNITO_CLIENT_ID', 'cliente-web')
  return import('../cognito')
}

function idToken(claims: Record<string, unknown>) {
  const b64 = (o: unknown) =>
    btoa(String.fromCharCode(...new TextEncoder().encode(JSON.stringify(o))))
      .replace(/\+/g, '-')
      .replace(/\//g, '_')
      .replace(/=+$/, '')
  return `${b64({ alg: 'RS256' })}.${b64(claims)}.firma`
}

type FetchFn = (url: string, init?: RequestInit) => Promise<Response>

let assign: ReturnType<typeof vi.fn<(url: string) => void>>

beforeEach(() => {
  localStorage.clear()
  sessionStorage.clear()
  assign = vi.fn<(url: string) => void>()
  vi.stubGlobal('location', { ...window.location, origin: 'http://localhost:5173', assign })
})

afterEach(() => {
  vi.unstubAllEnvs()
  vi.unstubAllGlobals()
})

describe('login con Cognito', () => {
  it('redirige al login con PKCE y canjea el código al volver', async () => {
    const auth = await loadAuth()
    expect(auth.authEnabled).toBe(true)

    await auth.startLogin('login', '/viajes')
    const url = new URL(assign.mock.calls[0]![0] as string)
    expect(url.origin + url.pathname).toBe(
      'https://juncan.auth.eu-west-3.amazoncognito.com/oauth2/authorize',
    )
    expect(url.searchParams.get('client_id')).toBe('cliente-web')
    expect(url.searchParams.get('redirect_uri')).toBe('http://localhost:5173/auth/callback')
    expect(url.searchParams.get('code_challenge_method')).toBe('S256')
    const state = url.searchParams.get('state')!

    const token = idToken({ sub: 'abc', email: 'ana@example.com', name: 'Ana López' })
    const fetchMock = vi.fn<FetchFn>(
      async () =>
        new Response(
          JSON.stringify({
            id_token: token,
            access_token: 'acc',
            refresh_token: 'ref',
            expires_in: 3600,
          }),
        ),
    )
    vi.stubGlobal('fetch', fetchMock)

    const returnTo = await auth.handleCallback(`?code=xyz&state=${state}`)
    expect(returnTo).toBe('/viajes')
    const body = fetchMock.mock.calls[0]![1]!.body as URLSearchParams
    expect(body.get('grant_type')).toBe('authorization_code')
    expect(body.get('code_verifier')).toBeTruthy()
    expect(auth.isLoggedIn()).toBe(true)
    expect(auth.currentUser()).toEqual({ sub: 'abc', email: 'ana@example.com', name: 'Ana López' })
    expect(await auth.getIdToken()).toBe(token)
  })

  it('rechaza una vuelta con otro state', async () => {
    const auth = await loadAuth()
    await auth.startLogin('signup')
    expect(assign.mock.calls[0]![0]).toContain('/signup?')
    await expect(auth.handleCallback('?code=xyz&state=otro')).rejects.toThrow('no es válida')
    expect(auth.isLoggedIn()).toBe(false)
  })

  it('renueva el token caducado con el refresh token', async () => {
    const auth = await loadAuth()
    localStorage.setItem(
      'juncan.auth',
      JSON.stringify({
        idToken: 'viejo',
        accessToken: 'a',
        refreshToken: 'ref',
        expiresAt: Date.now(),
      }),
    )
    vi.stubGlobal(
      'fetch',
      vi.fn<FetchFn>(
        async () =>
          new Response(JSON.stringify({ id_token: 'nuevo', access_token: 'b', expires_in: 3600 })),
      ),
    )
    expect(await auth.getIdToken()).toBe('nuevo')
    expect(auth.storedTokens()?.refreshToken).toBe('ref')
  })

  it('el cliente de la API envía el token y vuelve al login con un 401', async () => {
    const auth = await loadAuth()
    localStorage.setItem(
      'juncan.auth',
      JSON.stringify({
        idToken: 'tok',
        accessToken: 'a',
        refreshToken: null,
        expiresAt: Date.now() + 3_600_000,
      }),
    )
    const { request } = await import('../../api/client')
    const fetchMock = vi.fn<FetchFn>(async () => new Response('{}', { status: 401 }))
    vi.stubGlobal('fetch', fetchMock)

    await expect(request('/api/me')).rejects.toThrow('sesión')
    const headers = fetchMock.mock.calls[0]![1]!.headers as Record<string, string>
    expect(headers.Authorization).toBe('Bearer tok')
    expect(auth.isLoggedIn()).toBe(false)
  })
})
