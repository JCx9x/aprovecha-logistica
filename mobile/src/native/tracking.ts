import { Capacitor, registerPlugin } from '@capacitor/core'
import { Geolocation } from '@capacitor/geolocation'
import type { BackgroundGeolocationPlugin } from '@capacitor-community/background-geolocation'

import { toLocationPing, type LocationPing } from './location-ping'

/*
 * Seguimiento GPS del conductor durante una operación (historia E11-1).
 *
 * En iOS y Android usa @capacitor-community/background-geolocation, que sigue enviando posiciones
 * con la app en segundo plano o la pantalla apagada (en Android, con una notificación fija).
 * En el navegador cae a la geolocalización web, que solo funciona con la pestaña abierta.
 *
 * Toda la app pasa por este módulo: si se cambia de plugin (decisión abierta: gratuito o
 * comercial), solo cambia este fichero.
 */

const BackgroundGeolocation = registerPlugin<BackgroundGeolocationPlugin>('BackgroundGeolocation')

export class TrackingPermissionError extends Error {}

/** Arranca el seguimiento y devuelve la función que lo detiene. */
export async function startTracking(
  onPing: (ping: LocationPing) => void,
  onError: (error: Error) => void,
): Promise<() => Promise<void>> {
  if (Capacitor.isNativePlatform()) {
    const id = await BackgroundGeolocation.addWatcher(
      {
        backgroundTitle: 'Seguimiento activo',
        backgroundMessage: 'Compartiendo tu ubicación durante la operación.',
        requestPermissions: true,
        stale: false,
        distanceFilter: 50,
      },
      (location, error) => {
        if (error) {
          onError(
            error.code === 'NOT_AUTHORIZED'
              ? new TrackingPermissionError('La app no tiene permiso de ubicación.')
              : error,
          )
          return
        }
        if (location) onPing(toLocationPing(location))
      },
    )
    return () => BackgroundGeolocation.removeWatcher({ id })
  }

  const id = await Geolocation.watchPosition({ enableHighAccuracy: true }, (position, error) => {
    if (error || !position) {
      onError(error instanceof Error ? error : new Error('No se pudo obtener la ubicación.'))
      return
    }
    onPing(toLocationPing({ ...position.coords, time: position.timestamp }))
  })
  return () => Geolocation.clearWatch({ id })
}

/** Abre los ajustes del sistema para que el conductor conceda el permiso de ubicación. */
export function openLocationSettings(): Promise<void> {
  return BackgroundGeolocation.openSettings()
}

/**
 * Posición actual para fechar la prueba de recogida o entrega. Si no hay permiso o no llega a
 * tiempo, devuelve `null`: la prueba se registra igual, sin posición.
 */
export async function currentPosition(): Promise<{ lat: number; lon: number } | null> {
  try {
    const position = await Geolocation.getCurrentPosition({
      enableHighAccuracy: true,
      timeout: 10_000,
      maximumAge: 60_000,
    })
    return { lat: position.coords.latitude, lon: position.coords.longitude }
  } catch {
    return null
  }
}
