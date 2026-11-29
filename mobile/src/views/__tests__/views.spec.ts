import { beforeEach, describe, expect, it } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'
import { createPinia, setActivePinia, type Pinia } from 'pinia'
import App from '@/App.vue'
import router from '@/router'
import { installFakeApi } from '@web/__tests__/fake-api'

// Pantallas de la app del conductor (maquetas en docs/diseno/movil/) con la API (falsa).
const screens: [string, string][] = [
  ['/', 'Albacete → Cádiz'],
  ['/entrega', 'Córdoba'],
]

let pinia: Pinia

async function open(path: string) {
  await router.push(path)
  await router.isReady()
  const wrapper = mount(App, { global: { plugins: [router, pinia] } })
  await flushPromises()
  return wrapper
}

beforeEach(() => {
  localStorage.clear()
  pinia = createPinia()
  setActivePinia(pinia)
  installFakeApi()
})

describe('pantallas del conductor', () => {
  it.each(screens)('%s muestra «%s» y como mucho una acción principal', async (path, title) => {
    const wrapper = await open(path)
    expect(wrapper.find('h1').text()).toContain(title)
    expect(wrapper.findAll('.btn-primary').length).toBeLessThanOrEqual(1)
    wrapper.unmount()
  })

  it('la planta del tráiler marca las 12 posiciones libres en verde', async () => {
    const wrapper = await open('/')
    expect(wrapper.findAll('.slot.free')).toHaveLength(12)
    expect(wrapper.findAll('.slot.occ')).toHaveLength(21)
    wrapper.unmount()
  })

  it('la siguiente parada indica qué se recoge', async () => {
    const wrapper = await open('/')
    expect(wrapper.find('.next').text()).toContain('Recogida 4 palés')
    wrapper.unmount()
  })
})
