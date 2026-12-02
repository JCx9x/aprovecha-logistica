/**
 * Empresa con la que trabaja el usuario. Hasta tener Cognito y membresías (INF-3, E2-1) no hay
 * un «mis empresas» en la API: se elige una de la lista y se recuerda en el navegador.
 *
 * Se comparte con la app del conductor (mobile/): solo imports relativos.
 */
import { computed, ref } from 'vue'
import { defineStore } from 'pinia'
import { listOrganizations, type Organization } from '../api/organizations'

const STORAGE_KEY = 'juncan.orgId'

function readStored(): string | null {
  try {
    return localStorage.getItem(STORAGE_KEY)
  } catch {
    return null
  }
}

function store(id: string | null) {
  try {
    if (id) localStorage.setItem(STORAGE_KEY, id)
    else localStorage.removeItem(STORAGE_KEY)
  } catch {
    // almacenamiento no disponible (modo privado): solo se pierde el recuerdo
  }
}

export const useSessionStore = defineStore('session', () => {
  const organizations = ref<Organization[]>([])
  const orgId = ref<string | null>(readStored())
  const error = ref('')
  let loading: Promise<void> | null = null

  const org = computed(() => organizations.value.find((o) => o.id === orgId.value) ?? null)
  const isCarrier = computed(() => org.value?.kind === 'carrier' || org.value?.kind === 'both')
  const isShipper = computed(() => org.value?.kind === 'shipper' || org.value?.kind === 'both')

  async function reload() {
    error.value = ''
    try {
      organizations.value = await listOrganizations()
    } catch (e) {
      error.value = e instanceof Error ? e.message : String(e)
      organizations.value = []
    }
    // Sin respuesta (p. ej. la app del conductor sin cobertura) se conserva la empresa recordada
    if (!error.value && !org.value) select(organizations.value[0]?.id ?? null)
  }

  /** Carga las empresas una sola vez; las vistas la esperan antes de pedir sus datos. */
  function ensureLoaded(): Promise<void> {
    loading ??= reload()
    return loading
  }

  function select(id: string | null) {
    orgId.value = id
    store(id)
  }

  return { organizations, orgId, org, isCarrier, isShipper, error, ensureLoaded, reload, select }
})
