import { Camera } from '@capacitor/camera'

/**
 * Foto de un albarán o de la mercancía (historia E11-3). Devuelve una ruta que se puede usar en
 * `<img src>` y para leer el fichero antes de subirlo a S3 con una URL prefirmada.
 * Lanza un error si el conductor cancela.
 */
export async function takeDeliveryNotePhoto(): Promise<string> {
  const photo = await Camera.takePhoto({
    quality: 70, // suficiente para leer un albarán y ligero para subirlo con poca cobertura
    correctOrientation: true,
    webUseInput: true, // en el navegador, selector de fichero (sin PWA Elements)
  })
  if (!photo.webPath) throw new Error('No se pudo leer la foto.')
  return photo.webPath
}

/** Contenido de una foto hecha con `takeDeliveryNotePhoto`, listo para subirlo a la API. */
export async function photoBlob(webPath: string): Promise<Blob> {
  const response = await fetch(webPath)
  return response.blob()
}
