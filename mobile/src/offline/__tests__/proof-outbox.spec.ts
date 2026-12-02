import { describe, expect, it, vi } from 'vitest'
import type { Trip } from '@web/api/trips'
import {
  isRetryable,
  memoryProofStore,
  ProofOutbox,
  type QueuedProof,
  type SendProof,
} from '@/offline/proof-outbox'
import { lastKnownTrip, rememberTrip, withQueuedProofs } from '@/offline/offline-trip'

const proof = (id: string, minute: number, extra: Partial<QueuedProof> = {}) => ({
  id,
  orgId: 'org-1',
  bookingId: 'b-1',
  tripId: 't-1',
  stopId: `s-${id}`,
  stage: 'pickup' as const,
  recordedAt: `2026-12-10T09:${String(minute).padStart(2, '0')}:00Z`,
  photos: [new Blob(['jpg'], { type: 'image/jpeg' })],
  signature: null,
  receiverName: '',
  remarks: '',
  location: null,
  trackingConsent: false,
  ...extra,
})

const offline = () => new TypeError('Failed to fetch')
const apiError = (status: number, message = 'Error') =>
  Object.assign(new Error(message), { status })

describe('pruebas de entrega sin conexión', () => {
  it('con cobertura la envía en el acto y no deja nada guardado', async () => {
    const send = vi.fn<SendProof>().mockResolvedValue({})
    const outbox = new ProofOutbox(memoryProofStore(), send)
    expect(await outbox.add(proof('a', 1))).toEqual({ kind: 'sent' })
    expect(send).toHaveBeenCalledWith(expect.objectContaining({ id: 'a', state: 'pending' }))
    expect(outbox.items).toHaveLength(0)
  })

  it('sin cobertura la guarda y la envía al volver, en el orden en que se registraron', async () => {
    const send = vi.fn<SendProof>().mockRejectedValue(offline())
    const store = memoryProofStore()
    const outbox = new ProofOutbox(store, send)
    expect(await outbox.add(proof('entrega', 30, { stage: 'dropoff' }))).toEqual({
      kind: 'queued',
    })
    await store.put({ ...proof('recogida', 5), state: 'pending' })
    await outbox.load()
    expect(outbox.pendingCount).toBe(2)

    send.mockReset().mockResolvedValue({})
    await outbox.flush()
    expect(send.mock.calls.map(([p]) => p.id)).toEqual(['recogida', 'entrega'])
    expect(outbox.items).toHaveLength(0)
  })

  it('lo guardado sobrevive a cerrar la app (otra cola sobre el mismo almacén)', async () => {
    const store = memoryProofStore()
    await new ProofOutbox(store, vi.fn<SendProof>().mockRejectedValue(offline())).add(proof('a', 1))
    const send = vi.fn<SendProof>().mockResolvedValue({})
    const reopened = new ProofOutbox(store, send)
    await reopened.load()
    expect(reopened.pendingCount).toBe(1)
    await reopened.flush()
    expect(send).toHaveBeenCalledOnce()
    expect(reopened.items).toHaveLength(0)
  })

  it('si el envío falla a medias para y reintenta después con el mismo identificador', async () => {
    const send = vi
      .fn<SendProof>()
      .mockResolvedValueOnce({})
      .mockRejectedValueOnce(apiError(503))
      .mockResolvedValue({})
    const store = memoryProofStore()
    await store.put({ ...proof('a', 1), state: 'pending' })
    await store.put({ ...proof('b', 2), state: 'pending' })
    await store.put({ ...proof('c', 3), state: 'pending' })
    const outbox = new ProofOutbox(store, send)
    await outbox.flush()
    expect(outbox.items.map((p) => p.id)).toEqual(['b', 'c'])
    await outbox.flush()
    expect(send.mock.calls.map(([p]) => p.id)).toEqual(['a', 'b', 'b', 'c'])
    expect(outbox.items).toHaveLength(0)
  })

  it('una prueba que la API rechaza en el acto no se guarda: el conductor la corrige', async () => {
    const send = vi.fn<SendProof>().mockRejectedValue(apiError(422, 'Falta la firma'))
    const outbox = new ProofOutbox(memoryProofStore(), send)
    expect(await outbox.add(proof('a', 1))).toEqual({ kind: 'rejected', message: 'Falta la firma' })
    expect(outbox.items).toHaveLength(0)
  })

  it('una rechazada al sincronizar queda a la vista, no bloquea a las demás y se puede descartar', async () => {
    const send = vi
      .fn<SendProof>()
      .mockRejectedValueOnce(apiError(422, 'Ya registrada'))
      .mockResolvedValue({})
    const store = memoryProofStore()
    await store.put({ ...proof('a', 1), state: 'pending' })
    await store.put({ ...proof('b', 2), state: 'pending' })
    const changes = vi.fn<(items: QueuedProof[]) => void>()
    const outbox = new ProofOutbox(store, send, changes)
    await outbox.flush()
    expect(outbox.items).toEqual([
      expect.objectContaining({ id: 'a', state: 'rejected', error: 'Ya registrada' }),
    ])
    expect(changes).toHaveBeenLastCalledWith(outbox.items)
    await outbox.flush()
    expect(send).toHaveBeenCalledTimes(2)
    await outbox.discard('a')
    expect(outbox.items).toHaveLength(0)
  })

  it('dos envíos a la vez no mandan la misma prueba dos veces', async () => {
    let release!: () => void
    const send = vi
      .fn<SendProof>()
      .mockImplementation(() => new Promise<void>((resolve) => (release = resolve)))
    const store = memoryProofStore()
    await store.put({ ...proof('a', 1), state: 'pending' })
    const outbox = new ProofOutbox(store, send)
    const first = outbox.flush()
    const second = outbox.flush()
    await vi.waitFor(() => expect(send).toHaveBeenCalledOnce())
    release()
    await Promise.all([first, second])
    expect(send).toHaveBeenCalledOnce()
  })

  it('se reintenta sin cobertura, con la sesión caducada o con el servidor caído', () => {
    expect(isRetryable(offline())).toBe(true)
    expect(isRetryable(apiError(401))).toBe(true)
    expect(isRetryable(apiError(502))).toBe(true)
    expect(isRetryable(apiError(422))).toBe(false)
    expect(isRetryable(apiError(403))).toBe(false)
  })
})

describe('viaje sin conexión', () => {
  const trip = {
    id: 't-1',
    stops: [
      { id: 's-0', arrivedAt: '2026-12-10T08:00:00Z' },
      { id: 's-a', arrivedAt: null },
      { id: 's-b', arrivedAt: null },
    ],
  } as unknown as Trip

  it('da por hecha la parada con una prueba pendiente de enviar', () => {
    const shown = withQueuedProofs(trip, [
      { ...proof('a', 7), state: 'pending' },
      { ...proof('b', 9), state: 'rejected' },
    ])
    expect(shown.stops.map((s) => s.arrivedAt)).toEqual([
      '2026-12-10T08:00:00Z',
      '2026-12-10T09:07:00Z',
      null,
    ])
    expect(withQueuedProofs(trip, [])).toBe(trip)
  })

  it('recuerda el último viaje cargado por empresa', () => {
    localStorage.clear()
    rememberTrip('org-1', trip)
    expect(lastKnownTrip('org-1')).toEqual(trip)
    expect(lastKnownTrip('org-2')).toBeNull()
    rememberTrip('org-1', null)
    expect(lastKnownTrip('org-1')).toBeNull()
  })
})
