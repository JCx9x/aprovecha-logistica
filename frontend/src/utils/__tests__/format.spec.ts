import { describe, expect, it } from 'vitest'
import { formatDuration, formatEuros, formatKg, formatKm, formatM3 } from '../format'

// Intl usa espacios no separables entre cifra y símbolo; los normalizamos para comparar.
const plain = (s: string) => s.replace(/\s/g, ' ')

describe('format', () => {
  it('formatea céntimos como euros', () => {
    expect(plain(formatEuros(28000))).toBe('280 €')
    expect(plain(formatEuros(8250))).toBe('82,50 €')
    expect(plain(formatEuros(28000, true))).toBe('280,00 €')
    expect(plain(formatEuros(120000))).toBe('1.200 €')
  })

  it('formatea pesos, distancias, duraciones y volúmenes', () => {
    expect(formatKg(2400)).toBe('2.400 kg')
    expect(formatKm(355_400)).toBe('355 km')
    expect(formatDuration(225)).toBe('3 h 45 min')
    expect(formatDuration(45)).toBe('45 min')
    expect(formatDuration(120)).toBe('2 h')
    expect(formatM3(6.144)).toBe('6,14 m³')
  })
})
