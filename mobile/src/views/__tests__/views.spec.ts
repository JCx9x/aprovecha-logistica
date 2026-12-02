import { beforeEach, describe, expect, it } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'
import { createPinia, setActivePinia, type Pinia } from 'pinia'
import App from '@/App.vue'
import router from '@/router'
import {
  booking,
  installFakeApi,
  organization,
  pendingLegalStatus,
  trip,
} from '@web/__tests__/fake-api'

// Pantallas de la app del conductor (maquetas en docs/diseno/movil/) con la API (falsa).
const screens: [string, string][] = [
  ['/', 'Albacete → Cádiz'],
  ['/entrega', 'Córdoba'],
]

let pinia: Pinia
let fetchMock: ReturnType<typeof installFakeApi>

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
  fetchMock = installFakeApi()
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

  it('en la parada de una reserva pide la prueba de entrega con firma', async () => {
    // El viaje con la recogida de la reserva hecha: la siguiente parada es su entrega
    const withBooking = {
      ...trip,
      stops: [
        trip.stops[0]!,
        { ...booking.pickup!, id: 's-p', seq: 1.5, arrivedAt: booking.pickup!.arrivedAt },
        { ...booking.dropoff!, id: 's-d', seq: 1.75 },
        ...trip.stops.slice(1),
      ],
      loads: [
        ...trip.loads,
        {
          ...trip.loads[1]!,
          id: 'l3',
          source: 'booking' as const,
          bookingId: booking.id,
          pickupStopId: 's-p',
          dropoffStopId: 's-d',
        },
      ],
    }
    const fallback = fetchMock.getMockImplementation()!
    fetchMock.mockImplementation(async (url, init) =>
      url.split('?')[0]!.endsWith(`/trips/${trip.id}`)
        ? { ok: true, status: 200, json: async () => withBooking, blob: async () => new Blob() }
        : fallback(url, init),
    )
    const wrapper = await open('/entrega')
    expect(wrapper.find('h1').text()).toContain('Córdoba')
    expect(wrapper.find('.proof h2').text()).toBe('Prueba de entrega')
    expect(wrapper.find('.proof canvas').exists()).toBe(true)
    expect(wrapper.find('.proof .btn-primary').text()).toContain('Confirmar entrega')
    // La mercancía va a bordo: se puede compartir la ubicación
    expect(wrapper.text()).toContain('Compartir mi ubicación hasta la entrega')
    wrapper.unmount()
  })

  it('con condiciones sin aceptar, el conductor las acepta antes de ver su viaje', async () => {
    fetchMock = installFakeApi({ '/api/legal/status': pendingLegalStatus })
    const wrapper = await open('/entrega')
    expect(router.currentRoute.value.name).toBe('legal')
    expect(wrapper.find('.tabbar').exists()).toBe(false)
    for (const box of wrapper.findAll('input[type="checkbox"]')) await box.setValue(true)
    await wrapper.find('.btn-primary').trigger('click')
    await flushPromises()
    const posts = fetchMock.mock.calls.filter(([, init]) => init?.method === 'POST')
    expect(posts.map(([url]) => url)).toEqual(['/api/legal/acceptances'])
    expect(router.currentRoute.value.path).toBe('/entrega')
    wrapper.unmount()
  })

  it('sin cobertura enseña el último viaje cargado', async () => {
    // Primera vez con cobertura: se recuerda el viaje
    const first = await open('/entrega')
    first.unmount()
    // La app se vuelve a abrir sin cobertura
    pinia = createPinia()
    setActivePinia(pinia)
    fetchMock.mockRejectedValue(new TypeError('Failed to fetch'))
    const wrapper = await open('/entrega')
    expect(localStorage.getItem('juncan.orgId')).toBe(organization.id)
    expect(wrapper.find('h1').text()).toContain('Córdoba')
    expect(wrapper.text()).toContain('Sin conexión: estás viendo el último viaje cargado.')
    wrapper.unmount()
  })
})
