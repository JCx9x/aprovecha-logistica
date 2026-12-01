import { Capacitor } from '@capacitor/core'
import { PushNotifications } from '@capacitor/push-notifications'

/*
 * Notificaciones push (historias E7-3 y E10-2). En Android van por Firebase Cloud Messaging y
 * necesitan android/app/google-services.json; en iOS, la capacidad Push Notifications y una
 * clave APNs subida a Firebase: el backend envía siempre por FCM, también a iOS, así que la app
 * tiene que registrar el token de Firebase y no el de APNs (ver docs/avisos.md). Mientras no estén
 * configurados, VITE_PUSH_ENABLED se deja sin definir: registrar push sin Firebase cierra la app
 * en Android.
 */

export type PushStatus = 'granted' | 'denied' | 'unavailable'

const pushEnabled = import.meta.env.VITE_PUSH_ENABLED === 'true'

/** Plataforma con la que se guarda el token en el backend (POST /api/me/push-devices). */
export function pushPlatform(): 'android' | 'ios' | 'web' {
  const platform = Capacitor.getPlatform()
  return platform === 'android' || platform === 'ios' ? platform : 'web'
}

/** Pide permiso y registra el dispositivo. `onToken` recibe el token para enviarlo al backend. */
export async function registerPush(onToken: (token: string) => void): Promise<PushStatus> {
  if (!Capacitor.isNativePlatform() || !pushEnabled) return 'unavailable'

  let permission = await PushNotifications.checkPermissions()
  if (permission.receive === 'prompt' || permission.receive === 'prompt-with-rationale') {
    permission = await PushNotifications.requestPermissions()
  }
  if (permission.receive !== 'granted') return 'denied'

  await PushNotifications.addListener('registration', (token) => onToken(token.value))
  await PushNotifications.addListener('registrationError', (error) =>
    console.error('Error al registrar push', error),
  )
  await PushNotifications.register()
  return 'granted'
}
