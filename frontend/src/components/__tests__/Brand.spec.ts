import { describe, expect, it } from 'vitest'
import { mount } from '@vue/test-utils'
import BrandLogo from '../BrandLogo.vue'
import OfficialSeal from '../OfficialSeal.vue'

describe('marca JunCan', () => {
  it('muestra el sello JC con el nombre, o solo el sello con texto alternativo', () => {
    const withName = mount(BrandLogo)
    expect(withName.text()).toBe('JunCan')
    expect(withName.find('img').attributes('alt')).toBe('')

    const onlyMark = mount(BrandLogo, { props: { showName: false } })
    expect(onlyMark.text()).toBe('')
    expect(onlyMark.find('img').attributes('alt')).toBe('JunCan')
  })

  it('el sello oficial tiene texto alternativo', () => {
    const seal = mount(OfficialSeal, { props: { size: 64 } })
    expect(seal.attributes('alt')).toContain('e-CMR')
    expect(seal.attributes('width')).toBe('64')
  })
})
