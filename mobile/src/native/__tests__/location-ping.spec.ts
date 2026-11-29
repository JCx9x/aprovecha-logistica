import { describe, expect, it } from 'vitest'

import { toLocationPing } from '../location-ping'

describe('toLocationPing', () => {
  it('convierte m/s a km/h, redondea a un decimal y usa la hora UTC de la lectura', () => {
    const ping = toLocationPing({
      latitude: 38.9943,
      longitude: -1.8585,
      accuracy: 11.26,
      speed: 23.5107,
      time: Date.UTC(2026, 10, 29, 8, 30),
    })

    expect(ping).toEqual({
      recordedAt: '2026-11-29T08:30:00.000Z',
      latitude: 38.9943,
      longitude: -1.8585,
      speedKmh: 84.6,
      accuracyM: 11.3,
    })
  })

  it('deja la velocidad vacía si el GPS no la conoce y usa la hora actual si falta', () => {
    const ping = toLocationPing(
      { latitude: 37.3891, longitude: -5.9845, accuracy: null, speed: -1, time: null },
      () => Date.UTC(2026, 0, 1),
    )

    expect(ping.speedKmh).toBeNull()
    expect(ping.accuracyM).toBeNull()
    expect(ping.recordedAt).toBe('2026-01-01T00:00:00.000Z')
  })
})
