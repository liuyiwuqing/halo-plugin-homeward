import { mount } from '@vue/test-utils'
import { defineComponent, h } from 'vue'
import { describe, expect, it, vi } from 'vitest'

import CaseListPanel from './CaseListPanel.vue'
import type { MissingPersonCaseVO } from '@/type'

vi.mock('@halo-dev/components', () => ({
  VButton: defineComponent({
    inheritAttrs: false,
    setup(_, { attrs, slots }) {
      return () => h('button', attrs, slots.default?.())
    },
  }),
  VEmpty: defineComponent({
    props: ['title', 'description'],
    setup(props) {
      return () => h('div', { 'data-empty': props.title }, props.title)
    },
  }),
  VLoading: defineComponent({
    setup() {
      return () => h('div', { 'data-loading': '' }, 'loading')
    },
  }),
  VPagination: defineComponent({
    props: ['page', 'size'],
    emits: ['change'],
    setup() {
      return () => h('div', { 'data-pagination': '' })
    },
  }),
}))

function makeCase(overrides: Partial<MissingPersonCaseVO> = {}): MissingPersonCaseVO {
  return {
    name: 'case-chen',
    title: '寻找陈明远',
    personName: '陈明远',
    status: 'PUBLISHED',
    coverImage: 'https://cdn.example.org/broken-cover.jpg',
    ...overrides,
  }
}

function mountPanel(cases: MissingPersonCaseVO[]) {
  return mount(CaseListPanel, {
    props: {
      cases,
      page: 1,
      size: 30,
      total: cases.length,
      keyword: '',
      statusFilter: 'ALL' as const,
    },
  })
}

describe('CaseListPanel 封面兜底', () => {
  it('封面图片加载失败时切换首字母占位，且不影响其他正常封面', async () => {
    const broken = makeCase()
    const healthy = makeCase({
      name: 'case-lin',
      title: '寻找林小满',
      personName: '林小满',
      coverImage: 'https://cdn.example.org/ok.jpg',
    })
    const wrapper = mountPanel([broken, healthy])

    expect(wrapper.findAll('.homeward-case-cover img')).toHaveLength(2)

    await wrapper.get('.homeward-case-cover img').trigger('error')

    const covers = wrapper.findAll('.homeward-case-cover')
    expect(covers[0].find('img').exists()).toBe(false)
    expect(covers[0].text()).toBe('陈')
    expect(covers[1].find('img').exists()).toBe(true)
    expect(covers[1].find('img').attributes('src')).toBe('https://cdn.example.org/ok.jpg')
  })

  it('封面 URL 更新后重新尝试加载，失败后再次回到占位', async () => {
    const wrapper = mountPanel([makeCase()])

    await wrapper.get('.homeward-case-cover img').trigger('error')
    expect(wrapper.get('.homeward-case-cover').text()).toBe('陈')

    await wrapper.setProps({
      cases: [makeCase({ coverImage: 'https://cdn.example.org/new-cover.jpg' })],
    })

    const img = wrapper.get('.homeward-case-cover img')
    expect(img.attributes('src')).toBe('https://cdn.example.org/new-cover.jpg')

    await img.trigger('error')
    expect(wrapper.get('.homeward-case-cover').text()).toBe('陈')
  })

  it('没有封面地址的案例直接显示首字母占位', () => {
    const wrapper = mountPanel([makeCase({ coverImage: '' })])

    expect(wrapper.find('.homeward-case-cover img').exists()).toBe(false)
    expect(wrapper.get('.homeward-case-cover').text()).toBe('陈')
  })
})
