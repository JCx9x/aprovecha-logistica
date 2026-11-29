import { describe, expect, it } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'
import App from '@/App.vue'
import router from '@/router'

// Pantallas de la app del conductor (maquetas en docs/diseno/movil/).
const screens: [string, string][] = [
  ['/', 'Iveco Stralis 460'],
  ['/entrega', 'Valdepeñas'],
]

describe('pantallas del conductor', () => {
  it.each(screens)('%s muestra «%s» y como mucho una acción principal', async (path, title) => {
    await router.push(path)
    await router.isReady()
    const wrapper = mount(App, { global: { plugins: [router] } })
    await flushPromises()
    expect(wrapper.find('h1').text()).toContain(title)
    expect(wrapper.findAll('.btn-primary').length).toBeLessThanOrEqual(1)
    wrapper.unmount()
  })

  it('la planta del tráiler marca las 12 posiciones libres en verde', async () => {
    await router.push('/')
    const wrapper = mount(App, { global: { plugins: [router] } })
    await flushPromises()
    expect(wrapper.findAll('.slot.free')).toHaveLength(12)
    expect(wrapper.findAll('.slot.occ')).toHaveLength(21)
    wrapper.unmount()
  })
})
