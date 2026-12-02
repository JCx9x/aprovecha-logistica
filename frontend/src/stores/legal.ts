/**
 * Si la persona tiene condiciones legales vigentes sin aceptar. Lo consultan los guardias del
 * router de la web y de la app del conductor una vez por sesión; si la API responde 428 (el
 * operador ha publicado una versión nueva), se vuelve a consultar.
 *
 * Se comparte con la app del conductor (mobile/): solo imports relativos.
 */
import { ref } from 'vue'
import { defineStore } from 'pinia'
import { acceptLegalDocuments, getLegalStatus, type LegalStatus } from '../api/legal'

export const useLegalStore = defineStore('legal', () => {
  const status = ref<LegalStatus | null>(null)
  let loading: Promise<LegalStatus | null> | null = null

  async function load(): Promise<LegalStatus | null> {
    try {
      status.value = await getLegalStatus()
    } catch {
      // Sin respuesta no se bloquea la navegación: si falta aceptar, la API responderá 428.
      status.value = null
    }
    return status.value
  }

  /** Consulta el estado una sola vez (hasta `reset`). */
  function ensureLoaded(): Promise<LegalStatus | null> {
    loading ??= load()
    return loading
  }

  async function isPending(): Promise<boolean> {
    return (await ensureLoaded())?.pending ?? false
  }

  function reset() {
    loading = null
    status.value = null
  }

  async function accept(documentIds: string[]) {
    status.value = await acceptLegalDocuments(documentIds)
    loading = Promise.resolve(status.value)
    return status.value
  }

  return { status, ensureLoaded, isPending, reset, accept }
})
