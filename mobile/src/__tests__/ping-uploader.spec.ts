import { describe, expect, it, vi } from 'vitest'
import type { TrackingPing } from '@web/api/bookings'
import { PingUploader } from '@/ping-uploader'

type Send = (pings: TrackingPing[]) => Promise<unknown>

const ping = (second: number) => ({
  recordedAt: `2026-12-10T09:00:${String(second).padStart(2, '0')}Z`,
  latitude: 38.3,
  longitude: -3.9,
  speedKmh: 80,
  accuracyM: 8,
})

describe('envío de posiciones por lotes', () => {
  it('manda el lote al llegar al tamaño y con el formato de la API', async () => {
    const send = vi.fn<Send>().mockResolvedValue({})
    const uploader = new PingUploader(send, () => {}, 2)
    await uploader.add(ping(1))
    expect(send).not.toHaveBeenCalled()
    await uploader.add(ping(2))
    expect(send).toHaveBeenCalledWith([
      expect.objectContaining({
        recordedAt: '2026-12-10T09:00:01Z',
        location: { lat: 38.3, lon: -3.9 },
      }),
      expect.objectContaining({ recordedAt: '2026-12-10T09:00:02Z', speedKmh: 80, accuracyM: 8 }),
    ])
    expect(uploader.size).toBe(0)
  })

  it('sin cobertura guarda las posiciones y las reintenta después', async () => {
    const send = vi
      .fn<Send>()
      .mockRejectedValueOnce(new TypeError('Failed to fetch'))
      .mockResolvedValue({})
    const uploader = new PingUploader(send, () => {}, 1)
    await uploader.add(ping(1))
    expect(uploader.size).toBe(1)
    await uploader.add(ping(2))
    expect(send).toHaveBeenLastCalledWith([expect.anything(), expect.anything()])
    expect(uploader.size).toBe(0)
  })

  it('si ya no hay seguimiento activo descarta lo pendiente y avisa', async () => {
    const onEnded = vi.fn<() => void>()
    const send = vi
      .fn<Send>()
      .mockRejectedValue(Object.assign(new Error('No activo'), { status: 422 }))
    const uploader = new PingUploader(send, onEnded, 1)
    await uploader.add(ping(1))
    expect(onEnded).toHaveBeenCalledOnce()
    expect(uploader.size).toBe(0)
  })
})
