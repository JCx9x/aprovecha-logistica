import { describe, expect, it } from 'vitest'
import { mount } from '@vue/test-utils'
import TrailerGrid from '../TrailerGrid.vue'

describe('TrailerGrid', () => {
  it('pinta libres y ocupadas con su etiqueta accesible', () => {
    const slots = [
      { n: 1, load: 'FL-1' },
      { n: 2, load: null },
    ]
    const wrapper = mount(TrailerGrid, { props: { slots } })
    const items = wrapper.findAll('li')
    expect(items[0]!.classes()).toContain('occ')
    expect(items[0]!.attributes('aria-label')).toBe('Posición 1: ocupada (FL-1)')
    expect(items[1]!.classes()).toContain('free')
    expect(items[1]!.text()).toContain('Libre')
  })

  it('en modo compacto solo muestra el número', () => {
    const wrapper = mount(TrailerGrid, { props: { slots: [{ n: 7, load: null }], compact: true } })
    expect(wrapper.find('li').text()).toBe('7')
  })
})
