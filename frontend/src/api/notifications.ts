/** Avisos del usuario (E10-2): bandeja, preferencias y dispositivos push. Ver docs/avisos.md. */
import { request } from './client'

export type NotificationKind =
  | 'offer_received'
  | 'offer_accepted'
  | 'offer_rejected'
  | 'booking_paid'
  | 'booking_picked_up'
  | 'booking_delivered'
  | 'payment_released'
  | 'booking_cancelled'
  | 'incident_opened'
  | 'incident_resolved'
  | 'match_proposed'
  | 'trip_assigned'
  | 'chat_message'

export interface AppNotification {
  id: number
  kind: NotificationKind
  orgId: string | null
  title: string
  body: string
  /** Ruta de la web a la que lleva el aviso. */
  link: string
  readAt: string | null
  createdAt: string
}

export interface NotificationSettings {
  emailEnabled: boolean
  pushEnabled: boolean
}

export const listNotifications = () => request<AppNotification[]>('/api/me/notifications')

export const getUnreadCount = () =>
  request<{ count: number }>('/api/me/notifications/unread-count').then((r) => r.count)

export const markNotificationRead = (id: number) =>
  request<void>(`/api/me/notifications/${id}/read`, { method: 'POST' })

export const markAllNotificationsRead = () =>
  request<void>('/api/me/notifications/read-all', { method: 'POST' })

export const getNotificationSettings = () =>
  request<NotificationSettings>('/api/me/notification-settings')

export const saveNotificationSettings = (settings: NotificationSettings) =>
  request<NotificationSettings>('/api/me/notification-settings', {
    method: 'PUT',
    body: JSON.stringify(settings),
  })

/** Alta del token push de la app móvil (FCM). */
export const registerPushDevice = (token: string, platform: 'android' | 'ios' | 'web') =>
  request<void>('/api/me/push-devices', {
    method: 'POST',
    body: JSON.stringify({ token, platform }),
  })

export const unregisterPushDevice = (token: string, platform: 'android' | 'ios' | 'web') =>
  request<void>('/api/me/push-devices/unregister', {
    method: 'POST',
    body: JSON.stringify({ token, platform }),
  })
