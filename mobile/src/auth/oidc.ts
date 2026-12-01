import { App } from '@capacitor/app'
import { Browser } from '@capacitor/browser'
import { Capacitor } from '@capacitor/core'
import { SecureStorage } from '@aparajita/capacitor-secure-storage'
import { computed, ref } from 'vue'
import type { Router } from 'vue-router'
import { acceptDriverInvitation } from '@web/api/invitations-mobile'

const provider = import.meta.env.VITE_AUTH_PROVIDER ?? 'cognito'
const issuer = (import.meta.env.VITE_AUTH_URL ?? '').replace(/\/$/, '')
const clientId = import.meta.env.VITE_AUTH_CLIENT_ID ?? ''
const redirectUri = import.meta.env.VITE_AUTH_REDIRECT_URI ?? 'juncan://auth/callback'
export const authEnabled = Boolean(issuer && clientId)
const storageKey = 'oidc.tokens'
const pendingKey = 'oidc.pending'
const tokens = ref<TokenSet | null>(null)
let router: Router | null = null

interface TokenSet { id_token: string; access_token?: string; refresh_token?: string; expires_at: number }
interface Pending { state: string; verifier: string; returnTo: string }

function endpoints() {
  return provider === 'keycloak'
    ? { authorize: `${issuer}/protocol/openid-connect/auth`, token: `${issuer}/protocol/openid-connect/token`, logout: `${issuer}/protocol/openid-connect/logout` }
    : { authorize: `${issuer}/oauth2/authorize`, token: `${issuer}/oauth2/token`, logout: `${issuer}/logout` }
}
async function save(value: TokenSet | null) {
  if (value) await SecureStorage.set(storageKey, value as unknown as Record<string, unknown>)
  else await SecureStorage.remove(storageKey)
  tokens.value = value
}
async function load() { tokens.value = (await SecureStorage.get(storageKey)) as TokenSet | null }
function random(size: number) { const bytes = new Uint8Array(size); crypto.getRandomValues(bytes); return [...bytes].map((b) => b.toString(16).padStart(2, '0')).join('') }
async function challenge(verifier: string) {
  const digest = await crypto.subtle.digest('SHA-256', new TextEncoder().encode(verifier))
  return btoa(String.fromCharCode(...new Uint8Array(digest))).replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/, '')
}

export const isLoggedIn = computed(() => Boolean(tokens.value?.id_token))
export function getIdToken() { return tokens.value?.id_token ?? null }

export async function startLogin(returnTo = '/') {
  if (!authEnabled || !Capacitor.isNativePlatform()) return
  const verifier = random(32)
  const state = random(16)
  await SecureStorage.set(pendingKey, { state, verifier, returnTo } as Record<string, unknown>)
  const params = new URLSearchParams({ response_type: 'code', client_id: clientId, redirect_uri: redirectUri, scope: 'openid email profile', state, code_challenge: await challenge(verifier), code_challenge_method: 'S256' })
  await Browser.open({ url: `${endpoints().authorize}?${params}` })
}

async function callback(url: string) {
  const parsed = new URL(url)
  const code = parsed.searchParams.get('code')
  const state = parsed.searchParams.get('state')
  const pending = (await SecureStorage.get(pendingKey)) as Pending | null
  await SecureStorage.remove(pendingKey)
  if (!code || !state || !pending || state !== pending.state) throw new Error('Respuesta de login no válida')
  const response = await fetch(endpoints().token, { method: 'POST', headers: { 'Content-Type': 'application/x-www-form-urlencoded' }, body: new URLSearchParams({ grant_type: 'authorization_code', client_id: clientId, redirect_uri: redirectUri, code, code_verifier: pending.verifier }) })
  if (!response.ok) throw new Error('No se pudo completar el inicio de sesión')
  const body = await response.json() as { id_token: string; access_token?: string; refresh_token?: string; expires_in: number }
  await save({ ...body, expires_at: Date.now() + body.expires_in * 1000 })
  await finishInvitation()
  await router?.push(pending.returnTo || '/')
}
export async function getFreshToken() {
  if (!tokens.value) return null
  if (tokens.value.expires_at > Date.now() + 60_000) return tokens.value.id_token
  if (!tokens.value.refresh_token) { await logout(false); return null }
  const response = await fetch(endpoints().token, { method: 'POST', headers: { 'Content-Type': 'application/x-www-form-urlencoded' }, body: new URLSearchParams({ grant_type: 'refresh_token', client_id: clientId, refresh_token: tokens.value.refresh_token }) })
  if (!response.ok) { await logout(false); return null }
  const body = await response.json() as { id_token: string; access_token?: string; refresh_token?: string; expires_in: number }
  await save({ ...body, refresh_token: body.refresh_token ?? tokens.value.refresh_token, expires_at: Date.now() + body.expires_in * 1000 })
  return tokens.value.id_token
}
export async function logout(providerLogout = true) {
  const idToken = tokens.value?.id_token
  await save(null)
  if (providerLogout && idToken && authEnabled) await Browser.open({ url: `${endpoints().logout}?client_id=${encodeURIComponent(clientId)}&post_logout_redirect_uri=${encodeURIComponent(redirectUri)}&id_token_hint=${encodeURIComponent(idToken)}` })
  await router?.push('/login')
}
export async function setInvitation(token: string) { await SecureStorage.set('pending.invitation', token) }
async function finishInvitation() {
  const token = await SecureStorage.get('pending.invitation') as string | null
  if (!token) return
  await acceptDriverInvitation(token)
  await SecureStorage.remove('pending.invitation')
}
export async function initializeAuth(appRouter: Router) {
  router = appRouter
  if (!authEnabled) return
  await SecureStorage.setKeyPrefix('juncan-conductor_')
  await load()
  const handleUrl = async (url: string) => {
    try {
      if (url.startsWith('juncan://auth/callback')) await callback(url)
      else if (url.startsWith('juncan://invite/')) { await setInvitation(url.slice('juncan://invite/'.length)); if (isLoggedIn.value) await finishInvitation(); else await router?.push('/login') }
    } catch (error) { console.error(error) }
  }
  App.addListener('appUrlOpen', ({ url }) => handleUrl(url))
  const launch = await App.getLaunchUrl()
  if (launch?.url) await handleUrl(launch.url)
}
