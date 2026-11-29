import { describe, it, expect } from 'vitest'
import { mount } from '@vue/test-utils'
import CapacityBar from '../CapacityBar.vue'

describe('CapacityBar', () => {
  it('muestra las posiciones libres y el ancho proporcional', () => {
    const wrapper = mount(CapacityBar, {
      props: { label: 'Córdoba → Sevilla', free: 8, total: 33 },
    })
    expect(wrapper.text()).toContain('8 / 33 libres')
    const width = (wrapper.find('.capacity-free').element as HTMLElement).style.width
    expect(parseFloat(width)).toBeCloseTo((8 / 33) * 100, 1)
  })

  it('no se sale de los límites', () => {
    const wrapper = mount(CapacityBar, { props: { label: 'x', free: 50, total: 33 } })
    expect((wrapper.find('.capacity-free').element as HTMLElement).style.width).toBe('100%')
  })
})
