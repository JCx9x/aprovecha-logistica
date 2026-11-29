import { describe, expect, it, vi } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'
import App from '@/App.vue'
import router from '@/router'

// Cada pantalla de las maquetas (docs/diseno/) debe montarse sin errores con los datos de ejemplo.
const screens: [string, string][] = [
  ['/', 'Panel de aprovechamiento logístico'],
  ['/viajes/nuevo', 'Publicar viaje'],
  ['/envios/nuevo', 'Publicar mercancía'],
  ['/viajes/demo', 'Detalle del viaje'],
  ['/mapa', 'Mapa de oportunidades de carga'],
  ['/coincidencias/CO-4820', 'Coincidencia #CO-4820'],
  ['/operaciones/demo', 'Operación en curso'],
]

describe('pantallas', () => {
  vi.stubGlobal('fetch', vi.fn().mockResolvedValue({ ok: true, json: async () => [] }))

  it.each(screens)('%s muestra «%s»', async (path, title) => {
    await router.push(path)
    await router.isReady()
    const wrapper = mount(App, { global: { plugins: [router] } })
    await flushPromises()
    expect(wrapper.find('h1').text()).toContain(title)
    wrapper.unmount()
  })

  it.each(screens)('%s reserva el naranja para una sola acción principal', async (path) => {
    await router.push(path)
    const wrapper = mount(App, { global: { plugins: [router] } })
    await flushPromises()
    expect(wrapper.findAll('.btn-primary').length).toBeLessThanOrEqual(1)
    wrapper.unmount()
  })
})
