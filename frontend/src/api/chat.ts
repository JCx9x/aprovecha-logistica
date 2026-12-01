/** Chat entre cargador y transportista de una coincidencia (E10-1). Ver docs/api.md. */
import { Client } from '@stomp/stompjs'
import { apiWebSocketUrl, currentApiToken, request } from './client'

export interface ChatMessage {
  id: number
  matchId: string
  /** Se compara con la empresa activa para saber si el mensaje es propio. */
  senderOrgId: string
  senderName: string
  body: string
  createdAt: string
  readAt: string | null
}

export interface ChatContact {
  fullName: string
  role: 'owner' | 'dispatcher' | 'driver' | 'shipper_user'
  phone: string
}

export interface Conversation {
  matchId: string
  /** Reserva nacida de la coincidencia; hasta entonces no se muestran teléfonos. */
  bookingId: string | null
  counterpart: { orgId: string; legalName: string }
  contacts: ChatContact[]
  unread: number
  messages: ChatMessage[]
}

const base = (orgId: string, matchId: string) => `/api/organizations/${orgId}/matches/${matchId}`

export const getConversation = (orgId: string, matchId: string) =>
  request<Conversation>(`${base(orgId, matchId)}/conversation`)

export const listMessagesAfter = (orgId: string, matchId: string, afterId: number) =>
  request<ChatMessage[]>(`${base(orgId, matchId)}/messages?after=${afterId}`)

export const sendMessage = (orgId: string, matchId: string, body: string) =>
  request<ChatMessage>(`${base(orgId, matchId)}/messages`, {
    method: 'POST',
    body: JSON.stringify({ body }),
  })

export const markConversationRead = (orgId: string, matchId: string) =>
  request<void>(`${base(orgId, matchId)}/messages/read`, { method: 'POST' })

/**
 * Recibe en tiempo real los mensajes de la coincidencia (STOMP en `/ws`). Devuelve la función
 * que cierra la conexión. `onState` dice si está conectado: sin conexión, la pantalla consulta
 * la API cada cierto tiempo. En los tests no se abre ningún WebSocket.
 */
export function subscribeToMatch(
  matchId: string,
  onMessage: (message: ChatMessage) => void,
  onState: (connected: boolean) => void,
): () => void {
  if (import.meta.env.MODE === 'test' || typeof WebSocket === 'undefined') {
    onState(false)
    return () => {}
  }
  const client = new Client({
    brokerURL: apiWebSocketUrl(),
    reconnectDelay: 5000,
    beforeConnect: async (c) => {
      const token = await currentApiToken()
      c.connectHeaders = token ? { Authorization: `Bearer ${token}` } : {}
    },
    onConnect: () => {
      onState(true)
      client.subscribe(`/topic/matches/${matchId}`, (frame) => {
        onMessage(JSON.parse(frame.body) as ChatMessage)
      })
    },
    onWebSocketClose: () => onState(false),
    onStompError: () => onState(false),
  })
  client.activate()
  return () => void client.deactivate()
}
