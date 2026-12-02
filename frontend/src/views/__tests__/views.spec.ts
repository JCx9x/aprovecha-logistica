import { beforeEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'
import { createPinia, setActivePinia, type Pinia } from 'pinia'
import App from '@/App.vue'
import router from '@/router'
import { booking, installFakeApi, payment, pendingLegalStatus } from '@/__tests__/fake-api'
import { redirectTo } from '@/api/payments'

// Las páginas de Stripe no se abren en los tests
vi.mock('@/api/payments', async (importOriginal) => ({
  ...(await importOriginal<typeof import('@/api/payments')>()),
  redirectTo: vi.fn<(url: string) => void>(),
}))

// Cada pantalla de las maquetas (docs/diseno/) se monta con datos de la API (falsa).
const screens: [string, string][] = [
  ['/', 'Panel de aprovechamiento logístico'],
  ['/viajes/nuevo', 'Publicar viaje'],
  ['/envios/nuevo', 'Publicar mercancía'],
  ['/viajes/trip-1', 'Detalle del viaje · Albacete → Cádiz'],
  ['/mapa', 'Mapa de oportunidades de carga'],
  ['/coincidencias/match-1?viaje=trip-1', 'Coincidencia · Valdepeñas → Córdoba'],
  ['/coincidencias/match-1?envio=shp-1', 'Coincidencia · Valdepeñas → Córdoba'],
  ['/operaciones/booking-1', 'Operación en curso · Valdepeñas → Córdoba'],
  ['/viajes', 'Mis viajes'],
  ['/envios', 'Mis envíos'],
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
  vi.mocked(redirectTo).mockClear()
})

describe('pantallas', () => {
  it.each(screens)('%s muestra «%s»', async (path, title) => {
    const wrapper = await open(path)
    expect(wrapper.find('h1').text()).toContain(title)
    wrapper.unmount()
  })

  it.each(screens)('%s reserva el naranja para una sola acción principal', async (path) => {
    const wrapper = await open(path)
    expect(wrapper.findAll('.btn-primary').length).toBeLessThanOrEqual(1)
    wrapper.unmount()
  })

  it('Inicio muestra la empresa, el viaje activo y sus coincidencias', async () => {
    const wrapper = await open('/')
    expect(wrapper.find('.company').text()).toContain('Transportes Ejemplo S.L.')
    expect(wrapper.findAll('.slot.free')).toHaveLength(12)
    expect(wrapper.findAll('.slot.occ')).toHaveLength(21)
    expect(wrapper.find('.opportunity').text()).toContain('Valdepeñas')
    wrapper.unmount()
  })

  it('Coincidencia muestra la oferta de la otra parte y la acepta tras confirmar', async () => {
    const wrapper = await open('/coincidencias/match-1?envio=shp-1')
    expect(wrapper.find('.pricing-head').text()).toContain('Oferta del transportista')
    expect(wrapper.find('.pricing-head').text()).toContain('300')
    expect(wrapper.find('.history').text()).toContain('Pendiente')

    const accept = wrapper.find('.counter-actions .btn-primary')
    await accept.trigger('click')
    expect(accept.text()).toContain('Confirmar')
    expect(fetchMock.mock.calls.some(([, init]) => init?.method === 'POST')).toBe(false)

    await accept.trigger('click')
    await flushPromises()
    const posts = fetchMock.mock.calls.filter(([, init]) => init?.method === 'POST')
    expect(posts.map(([url]) => url)).toEqual([
      '/api/organizations/org-1/matches/match-1/offers/offer-1/accept',
    ])
    wrapper.unmount()
  })

  it('Coincidencia abre el chat con la otra parte y envía un mensaje', async () => {
    const wrapper = await open('/coincidencias/match-1?viaje=trip-1')
    const chat = wrapper.find('.chat')
    expect(chat.text()).toContain('Distribuciones Sur S.A.')
    expect(chat.text()).toContain('+34 600 111 222')
    expect(chat.text()).toContain('¿Podéis cargar a las 8?')

    await chat.find('input').setValue('Sí, muelle 3')
    await chat.find('form').trigger('submit')
    await flushPromises()
    const posts = fetchMock.mock.calls.filter(([, init]) => init?.method === 'POST')
    expect(posts.map(([url]) => url)).toEqual(['/api/organizations/org-1/matches/match-1/messages'])
    expect(JSON.parse(String(posts[0]![1]!.body))).toEqual({ body: 'Sí, muelle 3' })
    expect(wrapper.find('.chat .mine').text()).toContain('Sí, muelle 3')
    wrapper.unmount()
  })

  it('La campana muestra los avisos sin leer y lleva a su pantalla', async () => {
    const wrapper = await open('/')
    const bell = wrapper.find('.bell-button')
    expect(bell.text()).toContain('1')
    await bell.trigger('click')
    await flushPromises()
    expect(wrapper.find('.dropdown').text()).toContain('Nueva oferta: 300 €')
    expect(wrapper.find('.prefs').text()).toContain('Por email')

    await wrapper.find('.items button').trigger('click')
    await flushPromises()
    expect(fetchMock.mock.calls.some(([url]) => url === '/api/me/notifications/7/read')).toBe(true)
    expect(router.currentRoute.value.fullPath).toBe('/coincidencias/match-1?viaje=trip-1')
    wrapper.unmount()
  })

  it('Operación en curso sigue la reserva: recogida hecha y en tránsito', async () => {
    const wrapper = await open('/operaciones/booking-1')
    const steps = wrapper.findAll('.timeline li')
    expect(steps.map((s) => s.classes().find((c) => c !== 'strong'))).toEqual([
      'done',
      'done',
      'done',
      'current',
      'pending',
    ])
    expect(wrapper.find('.head .badge').text()).toBe('En tránsito')
    expect(wrapper.find('.facts').text()).toContain('Camiones Ejemplo S.L.')
    expect(wrapper.find('.facts').text()).toContain('Manuel R.')
    expect(wrapper.find('.payment').text()).toContain('300')
    expect(wrapper.find('.payment').text()).toContain('Pagado · retenido')
    expect(wrapper.find('.payment .btn-primary').exists()).toBe(false)
    expect(wrapper.find('.tracking-head').text()).toContain('Última posición')
    expect(wrapper.find('.position').text()).toContain('82.5 km/h')
    expect(wrapper.find('.pod').text()).toContain('Un palé con el film roto')
    wrapper.unmount()
  })

  it('Operación en curso deja pagar al cargador en Stripe', async () => {
    fetchMock = installFakeApi({
      '/api/organizations/org-1/bookings/booking-1/payment': {
        ...payment,
        status: null,
        heldAt: null,
        canPay: true,
      },
    })
    const wrapper = await open('/operaciones/booking-1')
    expect(wrapper.find('.timeline li:nth-child(2)').text()).toContain('Pendiente de pago')
    const pay = wrapper.find('.payment .btn-primary')
    expect(pay.text()).toContain('Pagar 300,00')
    expect(wrapper.find('.payment').text()).toContain('Comisión de JunCan')

    await pay.trigger('click')
    await flushPromises()
    const posts = fetchMock.mock.calls.filter(([, init]) => init?.method === 'POST')
    expect(posts.map(([url]) => url)).toEqual([
      '/api/organizations/org-1/bookings/booking-1/payment/checkout',
    ])
    expect(redirectTo).toHaveBeenCalledWith('https://checkout.stripe.com/c/pay/cs_test_1')
    wrapper.unmount()
  })

  it('Sin Stripe configurado la operación avisa de que el cobro va fuera', async () => {
    fetchMock = installFakeApi({
      '/api/organizations/org-1/bookings/booking-1/payment': {
        ...payment,
        paymentsEnabled: false,
        status: null,
        canPay: false,
      },
    })
    const wrapper = await open('/operaciones/booking-1')
    expect(wrapper.find('.payment').text()).toContain('todavía no está disponible')
    expect(wrapper.find('.timeline li:nth-child(2)').text()).toContain('Cobro fuera de JunCan')
    wrapper.unmount()
  })

  it('Backoffice: el operador elige viaje y mercancía y crea una coincidencia manual', async () => {
    fetchMock = installFakeApi({
      '/api/operator/trips': [
        {
          id: 'trip-9',
          orgId: 'org-2',
          orgName: 'Camiones Ejemplo S.L.',
          status: 'published',
          departureAt: '2026-12-10T06:00:00Z',
          originAddress: 'Albacete',
          destinationAddress: 'Cádiz',
          stops: [
            { address: 'Albacete', location: { lat: 38.9943, lon: -1.8585 } },
            { address: 'Cádiz', location: { lat: 36.5271, lon: -6.2886 } },
          ],
          freePositions: [12],
          minFreePositions: 12,
          maxDetourKm: 40,
          priceFloorCents: null,
        },
      ],
      '/api/operator/shipments': [
        {
          id: 'shp-9',
          orgId: 'org-3',
          orgName: 'Cargas del Sur S.L.',
          status: 'open',
          pickupAddress: 'Córdoba',
          pickupLocation: { lat: 37.8882, lon: -4.7794 },
          pickupFrom: '2026-12-10T08:00:00Z',
          pickupTo: '2026-12-10T12:00:00Z',
          dropoffAddress: 'Sevilla',
          dropoffLocation: { lat: 37.3891, lon: -5.9845 },
          dropoffFrom: '2026-12-10T14:00:00Z',
          dropoffTo: '2026-12-10T20:00:00Z',
          totalPositions: 4,
          totalWeightKg: 2500,
          totalVolumeM3: 6,
          targetPriceCents: 18000,
          createdAt: '2026-12-01T09:00:00Z',
        },
      ],
    })
    const wrapper = await open('/operador/backoffice')
    expect(wrapper.find('h1').text()).toBe('Viajes y mercancías abiertos')
    expect(wrapper.findAll('.map .trip')).toHaveLength(1)
    expect(wrapper.findAll('.map .shipment')).toHaveLength(1)
    const create = wrapper.find('.proposal .btn-primary')
    expect(create.attributes('disabled')).toBeDefined()

    const items = wrapper.findAll('.items .item')
    await items[0]!.trigger('click')
    await wrapper.find('.map .shipment').trigger('click')
    expect(wrapper.find('.proposal').text()).toContain('Córdoba → Sevilla')
    await create.trigger('click')
    await flushPromises()

    const posts = fetchMock.mock.calls.filter(([, init]) => init?.method === 'POST')
    expect(posts.map(([url]) => url)).toEqual(['/api/operator/matches'])
    expect(JSON.parse(posts[0]![1]!.body as string)).toEqual({
      tripId: 'trip-9',
      shipmentId: 'shp-9',
    })
    expect(wrapper.find('.success').text()).toContain('Coincidencia creada')
    wrapper.unmount()
  })

  it('Métricas del piloto muestra la tasa de cierre y el precio medio', async () => {
    fetchMock = installFakeApi({
      '/api/operator/metrics': {
        from: '2026-09-02',
        to: '2026-12-01',
        corridor: null,
        tripsPublished: 14,
        shipmentsPublished: 30,
        matches: 20,
        manualMatches: 5,
        bookings: 7,
        cancelledBookings: 1,
        deliveredBookings: 4,
        closeRate: 0.35,
        avgPriceCents: 26500,
        avgPricePerPalletCents: 4400,
        avgHoursToMatch: 18.5,
        openIncidents: 1,
      },
    })
    const wrapper = await open('/operador/metricas')
    expect(wrapper.find('h1').text()).toBe('Métricas del piloto')
    const text = wrapper.find('.tiles').text()
    expect(text).toContain('35 %')
    expect(text).toContain('265')
    expect(text).toContain('18,5 h')
    expect(text).toContain('5 manuales')
    wrapper.unmount()
  })

  it('Ajustes: el operador cambia el margen y el precio mínimo', async () => {
    const wrapper = await open('/operador/ajustes')
    expect(wrapper.find('h1').text()).toBe('Ajustes de la plataforma')
    const save = wrapper.find('.actions .btn-primary')
    expect(save.attributes('disabled')).toBeDefined()
    const minimum = wrapper.find('[data-key="pricingMinimumCents"] input')
    expect((minimum.element as HTMLInputElement).value).toBe('50')
    const retention = wrapper.find('[data-key="trackingRetentionDays"]')
    expect((retention.find('input').element as HTMLInputElement).value).toBe('30')
    expect(retention.text()).toContain('Entre 1 y 365 días')

    await wrapper.find('[data-key="pricingMarginPercent"] input').setValue('12,5')
    await minimum.setValue('60')
    expect(save.attributes('disabled')).toBeUndefined()
    await wrapper.find('form').trigger('submit')
    await flushPromises()

    const puts = fetchMock.mock.calls.filter(([, init]) => init?.method === 'PUT')
    expect(puts.map(([url]) => url)).toEqual(['/api/operator/settings'])
    expect(JSON.parse(puts[0]![1]!.body as string)).toEqual({
      values: { pricingMarginPercent: 12.5, pricingMinimumCents: 6000 },
    })
    expect(wrapper.find('.success').text()).toBe('Ajustes guardados.')
    expect(wrapper.find('[data-key="pricingMinimumCents"]').text()).toContain('por defecto 50 €')
    wrapper.unmount()
  })

  it('Operación en curso avisa de cuándo se transferirá al transportista tras la entrega', async () => {
    fetchMock = installFakeApi({
      '/api/organizations/org-1/bookings/booking-1/payment': {
        ...payment,
        releaseAfter: '2026-12-11T19:00:00Z',
      },
    })
    const wrapper = await open('/operaciones/booking-1')
    expect(wrapper.find('.payment').text()).toContain('se transferirá al transportista')
    wrapper.unmount()
  })

  it('Operación en curso deja cancelar antes de la recogida avisando de la penalización', async () => {
    fetchMock = installFakeApi({
      '/api/organizations/org-1/bookings/booking-1': {
        ...booking,
        status: 'paid',
        proofs: [],
        cancellation: { ...booking.cancellation, canCancel: true, feeCents: 6000 },
      },
    })
    const wrapper = await open('/operaciones/booking-1')
    const card = wrapper.find('.cancellation')
    expect(card.text()).toContain('60,00')
    await card.find('button').trigger('click')
    await card.find('input').setValue('Ya no hace falta')
    await card.find('.btn-danger-soft').trigger('click')
    await flushPromises()

    const posts = fetchMock.mock.calls.filter(([, init]) => init?.method === 'POST')
    expect(posts.map(([url]) => url)).toEqual([
      '/api/organizations/org-1/bookings/booking-1/cancel',
    ])
    expect(JSON.parse(posts[0]![1]!.body as string)).toEqual({ reason: 'Ya no hace falta' })
    expect(wrapper.find('.cancellation').text()).toContain('Reserva cancelada')
    expect(wrapper.find('.head .badge').text()).toBe('Cancelada')
    wrapper.unmount()
  })

  it('Operación en curso abre una incidencia y avisa de que el pago queda retenido', async () => {
    const wrapper = await open('/operaciones/booking-1')
    expect(wrapper.find('.cancellation').exists()).toBe(false) // ya recogida
    const card = wrapper.find('.incidents')
    await card.find('button').trigger('click')
    await card.find('select').setValue('damage')
    await card.find('textarea').setValue('Palé roto')
    await card.find('form').trigger('submit')
    await flushPromises()

    const posts = fetchMock.mock.calls.filter(([, init]) => init?.method === 'POST')
    expect(posts.map(([url]) => url)).toEqual([
      '/api/organizations/org-1/bookings/booking-1/incidents',
    ])
    expect(JSON.parse(posts[0]![1]!.body as string)).toEqual({
      kind: 'damage',
      description: 'Palé roto',
    })
    wrapper.unmount()
  })

  it('Operación en curso muestra el pago retenido por una incidencia abierta', async () => {
    fetchMock = installFakeApi({
      '/api/organizations/org-1/bookings/booking-1/payment': {
        ...payment,
        blockedByIncident: true,
        failureReason: 'Transferencia retenida: hay una incidencia abierta',
      },
    })
    const wrapper = await open('/operaciones/booking-1')
    expect(wrapper.find('.payment').text()).toContain('incidencia abierta')
    expect(wrapper.find('.payment .error').exists()).toBe(false)
    wrapper.unmount()
  })

  it('Incidencias: el operador resuelve con reembolso al cargador', async () => {
    fetchMock = installFakeApi({
      '/api/operator/incidents': [
        {
          incident: {
            id: 'inc-1',
            kind: 'missing',
            description: 'Faltan dos palés',
            openedBy: 'shipper',
            blocksPayout: true,
            createdAt: '2026-12-10T19:00:00Z',
            resolvedAt: null,
            outcome: null,
            resolution: null,
          },
          bookingId: 'booking-1',
          bookingStatus: 'delivered',
          priceCents: 30000,
          carrier: booking.carrier,
          shipper: booking.shipper,
          route: 'Valdepeñas → Córdoba',
        },
      ],
    })
    const wrapper = await open('/operador/incidencias')
    expect(wrapper.find('h1').text()).toBe('Incidencias abiertas')
    expect(wrapper.find('.review-card').text()).toContain('Faltan dos palés')
    await wrapper.find('.review-card input').setValue('Faltaban, según el albarán')
    await wrapper.find('.review-card .btn-danger-soft').trigger('click')
    await flushPromises()

    const posts = fetchMock.mock.calls.filter(([, init]) => init?.method === 'POST')
    expect(posts.map(([url]) => url)).toEqual(['/api/operator/incidents/inc-1/resolve'])
    expect(JSON.parse(posts[0]![1]!.body as string)).toEqual({
      outcome: 'refund',
      resolution: 'Faltaban, según el albarán',
    })
    wrapper.unmount()
  })

  it('Empresas: el transportista activa los cobros con Stripe', async () => {
    const wrapper = await open('/empresas')
    const card = wrapper.find('.payout-card')
    expect(card.text()).toContain('Sin activar')
    await card.find('button').trigger('click')
    await flushPromises()
    const posts = fetchMock.mock.calls.filter(([, init]) => init?.method === 'POST')
    expect(posts.map(([url]) => url)).toEqual([
      '/api/organizations/org-1/payout-account/onboarding-link',
    ])
    expect(redirectTo).toHaveBeenCalled()
    wrapper.unmount()
  })

  it('Coincidencia muestra el precio recomendado con su cálculo y lo usa en la oferta', async () => {
    const wrapper = await open('/coincidencias/match-1?envio=shp-1')
    const card = wrapper.find('.estimate')
    expect(card.text()).toContain('Precio recomendado')
    expect(card.text()).toContain('270')
    expect(card.find('.lines').exists()).toBe(false)
    await card.find('.explain').trigger('click')
    expect(card.findAll('.lines tr')).toHaveLength(5)
    expect(card.text()).toContain('todavía no incluye peajes')

    await card.find('.btn-secondary').trigger('click')
    const input = wrapper.find('.counter input[type="number"]').element as HTMLInputElement
    expect(input.value).toBe('270')
    wrapper.unmount()
  })

  it('Coincidencia envía una contraoferta con importe en céntimos y condiciones', async () => {
    const wrapper = await open('/coincidencias/match-1?envio=shp-1')
    await wrapper.find('.counter input[type="number"]').setValue(285)
    await wrapper.find('.counter input:not([type])').setValue('Carga a primera hora')
    await wrapper.find('form.counter').trigger('submit')
    await flushPromises()

    const posts = fetchMock.mock.calls.filter(([, init]) => init?.method === 'POST')
    expect(posts.map(([url]) => url)).toEqual(['/api/organizations/org-1/matches/match-1/offers'])
    expect(JSON.parse(posts[0]![1]!.body as string)).toEqual({
      amountCents: 28500,
      conditions: 'Carga a primera hora',
    })
    wrapper.unmount()
  })

  it('Publicar viaje envía las paradas con coordenadas y publica', async () => {
    const wrapper = await open('/viajes/nuevo')
    const inputs = wrapper.findAll('input[list="places"]')
    await inputs[0]!.setValue('Albacete')
    await inputs[1]!.setValue('cadiz')
    await wrapper.find('input[type="datetime-local"]').setValue('2026-12-10T07:00')
    for (let i = 0; i < 4; i++) await wrapper.find('.summary-actions .btn-dark').trigger('click')
    await wrapper.find('.summary-actions .btn-primary').trigger('click')
    await flushPromises()

    const posts = fetchMock.mock.calls.filter(([, init]) => init?.method === 'POST')
    expect(posts.map(([url]) => url)).toEqual([
      '/api/organizations/org-1/trips',
      '/api/organizations/org-1/trips/trip-1/publish',
    ])
    const body = JSON.parse(posts[0]![1]!.body as string)
    expect(body.vehicleId).toBe('veh-1')
    expect(body.stops).toEqual([
      { location: { lat: 38.9943, lon: -1.8585 }, address: 'Albacete' },
      { location: { lat: 36.5271, lon: -6.2886 }, address: 'cadiz' },
    ])
    expect(router.currentRoute.value.path).toBe('/viajes/trip-1')
    wrapper.unmount()
  })

  it('Con condiciones sin aceptar lleva a aceptarlas y vuelve a la pantalla pedida', async () => {
    fetchMock = installFakeApi({ '/api/legal/status': pendingLegalStatus })
    const wrapper = await open('/viajes')
    expect(router.currentRoute.value.name).toBe('legal')
    expect(wrapper.find('h1').text()).toBe('Condiciones legales')
    expect(wrapper.find('.main-nav').exists()).toBe(false)
    expect(wrapper.findAll('.legal-doc')).toHaveLength(2)
    expect(wrapper.text()).toContain('Versión borrador-2026-11')
    // Ninguna llamada a la API de la plataforma antes de aceptar
    expect(fetchMock.mock.calls.some(([url]) => String(url).startsWith('/api/organizations'))).toBe(
      false,
    )

    const accept = wrapper.find('.btn-primary')
    expect(accept.attributes('disabled')).toBeDefined()
    const boxes = wrapper.findAll('input[type="checkbox"]')
    await boxes[0]!.setValue(true)
    expect(accept.attributes('disabled')).toBeDefined()
    await boxes[1]!.setValue(true)
    expect(accept.attributes('disabled')).toBeUndefined()
    await accept.trigger('click')
    await flushPromises()

    const posts = fetchMock.mock.calls.filter(([, init]) => init?.method === 'POST')
    expect(posts.map(([url]) => url)).toEqual(['/api/legal/acceptances'])
    expect(JSON.parse(posts[0]![1]!.body as string)).toEqual({
      documentIds: ['legal-terms-1', 'legal-privacy-1'],
    })
    expect(router.currentRoute.value.path).toBe('/viajes')
    wrapper.unmount()
  })

  it('Con todo aceptado, /condiciones muestra las versiones y cuándo se aceptaron', async () => {
    const wrapper = await open('/condiciones')
    expect(wrapper.findAll('.legal-doc')).toHaveLength(2)
    expect(wrapper.text()).toContain('Aceptada el')
    expect(wrapper.find('.btn-primary').exists()).toBe(false)
    wrapper.unmount()
  })

  it('Condiciones legales: el operador publica una versión nueva tras confirmar', async () => {
    const wrapper = await open('/operador/condiciones')
    expect(wrapper.find('h1').text()).toBe('Condiciones legales')
    expect(wrapper.findAll('.btn-primary')).toHaveLength(1)
    await wrapper.find('.table .btn-link').trigger('click')
    await wrapper.find('input[placeholder="p. ej. 2027-01"]').setValue('2027-01')
    const publish = wrapper.find('.actions .btn-primary')
    await publish.trigger('click')
    expect(publish.text()).toContain('Confirmar')
    expect(fetchMock.mock.calls.some(([, init]) => init?.method === 'POST')).toBe(false)
    await publish.trigger('click')
    await flushPromises()

    const posts = fetchMock.mock.calls.filter(([, init]) => init?.method === 'POST')
    expect(posts.map(([url]) => url)).toEqual(['/api/operator/legal/documents'])
    expect(JSON.parse(posts[0]![1]!.body as string)).toMatchObject({
      kind: 'terms',
      version: '2027-01',
      title: 'Condiciones generales de uso',
    })
    expect(wrapper.find('.publish .success').text()).toContain('2027-01')
    wrapper.unmount()
  })

  it('Detalle del viaje asigna un conductor de la empresa', async () => {
    const wrapper = await open('/viajes/trip-1')
    const select = wrapper.find('select[data-test="driver"]')
    expect(select.findAll('option').map((o) => o.text())).toEqual([
      'Sin conductor asignado',
      'Manuel Rodríguez · Conductor',
      'Marta Ruiz · Propietario',
    ])
    await select.setValue('user-2')
    await flushPromises()

    const put = fetchMock.mock.calls.find(([, init]) => init?.method === 'PUT')
    expect(put?.[0]).toBe('/api/organizations/org-1/trips/trip-1/driver')
    expect(JSON.parse(put![1]!.body as string)).toEqual({ driverId: 'user-2' })
    expect(wrapper.text()).toContain('Manuel Rodríguez verá el viaje en su app y le hemos avisado.')
    wrapper.unmount()
  })

  it('Publicar viaje puede llevar ya el conductor', async () => {
    const wrapper = await open('/viajes/nuevo')
    const inputs = wrapper.findAll('input[list="places"]')
    await inputs[0]!.setValue('Albacete')
    await inputs[1]!.setValue('Cádiz')
    await wrapper.find('input[type="datetime-local"]').setValue('2026-12-10T07:00')
    await wrapper.find('select[data-test="driver"]').setValue('user-2')
    for (let i = 0; i < 4; i++) await wrapper.find('.summary-actions .btn-dark').trigger('click')
    await wrapper.find('.summary-actions .btn-primary').trigger('click')
    await flushPromises()

    const post = fetchMock.mock.calls.find(([, init]) => init?.method === 'POST')
    expect(JSON.parse(post![1]!.body as string).driverId).toBe('user-2')
    wrapper.unmount()
  })
})
