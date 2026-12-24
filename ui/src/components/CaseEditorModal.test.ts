import { flushPromises, mount } from '@vue/test-utils'
import { defineComponent, h } from 'vue'
import { describe, expect, it, vi } from 'vitest'

import CaseEditorModal from './CaseEditorModal.vue'

const api = vi.hoisted(() => ({
  checkCaseDuplicates: vi.fn(),
  reviewCaseWithAi: vi.fn(),
}))
vi.mock('@/api', () => api)

vi.mock('@halo-dev/components', () => ({
  VButton: defineComponent({
    inheritAttrs: false,
    setup(_, { attrs, slots }) {
      return () => h('button', attrs, slots.default?.())
    },
  }),
  VModal: defineComponent({
    props: ['title', 'visible'],
    setup(props, { slots }) {
      return () =>
        props.visible === false
          ? null
          : h('div', { 'data-modal-title': props.title }, [slots.default?.(), slots.footer?.()])
    },
  }),
}))

const FormKitStub = defineComponent({
  inheritAttrs: false,
  props: ['modelValue', 'type', 'name', 'label'],
  emits: ['update:modelValue'],
  setup(props, { attrs, emit }) {
    return () =>
      h('input', {
        ...attrs,
        name: props.name,
        type: props.type === 'number' ? 'number' : 'text',
        value: props.modelValue ?? '',
        'aria-label': props.label,
        onInput: (event: Event) => {
          emit('update:modelValue', (event.target as HTMLInputElement).value)
        },
      })
  },
})

describe('CaseEditorModal', () => {
  it('由 visible 控制弹窗展示，不依赖反复挂载表单', async () => {
    const wrapper = mount(CaseEditorModal, {
      props: { visible: false },
      global: { components: { FormKit: FormKitStub } },
    })

    expect(wrapper.find('[role="dialog"]').exists()).toBe(false)

    await wrapper.setProps({ visible: true })

    expect(wrapper.get('[role="dialog"]').text()).toContain('新增寻亲案例')
  })

  it('提交有效信息时向页面交付案例数据', async () => {
    const wrapper = mount(CaseEditorModal, {
      props: { visible: true },
      global: { components: { FormKit: FormKitStub } },
    })

    await wrapper.get('[name="personName"]').setValue('林小满')
    await wrapper.get('[name="title"]').setValue('寻找林小满')
    await wrapper.get('[data-testid="save-case"]').trigger('click')

    expect(wrapper.emitted('save')?.[0]).toEqual([
      expect.objectContaining({ personName: '林小满', title: '寻找林小满' }),
    ])
  })

  it('姓名为空时阻止保存并给出明确提示', async () => {
    const wrapper = mount(CaseEditorModal, {
      props: { visible: true },
      global: { components: { FormKit: FormKitStub } },
    })

    await wrapper.get('[data-testid="save-case"]').trigger('click')

    expect(wrapper.emitted('save')).toBeUndefined()
    expect(wrapper.get('[role="alert"]').text()).toContain('请填写失踪人员姓名')
  })

  it('编辑已有案例时回填完整联系信息', () => {
    const wrapper = mount(CaseEditorModal, {
      props: {
        visible: true,
        caseData: {
          name: 'case-lin-xiaoman',
          personName: '林小满',
          title: '寻找林小满',
          contactName: '林海',
          contactPhone: '13800138000',
        },
      },
      global: { components: { FormKit: FormKitStub } },
    })

    expect(wrapper.attributes('data-modal-title')).toBe('编辑寻亲案例')
    expect(wrapper.get('[name="contactName"]').element).toHaveProperty('value', '林海')
    expect(wrapper.get('[name="contactPhone"]').element).toHaveProperty('value', '13800138000')
  })

  it('联系电话格式异常时阻止保存', async () => {
    const wrapper = mount(CaseEditorModal, {
      props: { visible: true },
      global: { components: { FormKit: FormKitStub } },
    })

    await wrapper.get('[name="personName"]').setValue('林小满')
    await wrapper.get('[name="contactPhone"]').setValue('这不是电话号码')
    await wrapper.get('[data-testid="save-case"]').trigger('click')

    expect(wrapper.emitted('save')).toBeUndefined()
    expect(wrapper.get('[role="alert"]').text()).toContain('联系电话格式不正确')
  })

  it('Slug 含空格或特殊字符时阻止保存', async () => {
    const wrapper = mount(CaseEditorModal, {
      props: { visible: true },
      global: { components: { FormKit: FormKitStub } },
    })

    await wrapper.get('[name="personName"]').setValue('林小满')
    await wrapper.get('[name="slug"]').setValue('Lin Xiao Man!')
    await wrapper.get('[data-testid="save-case"]').trigger('click')

    expect(wrapper.emitted('save')).toBeUndefined()
    expect(wrapper.get('[role="alert"]').text()).toContain('Slug 只能包含小写字母、数字和连字符')
  })

  it('来源链接不是 HTTP 地址时阻止保存', async () => {
    const wrapper = mount(CaseEditorModal, {
      props: { visible: true },
      global: { components: { FormKit: FormKitStub } },
    })

    await wrapper.get('[name="personName"]').setValue('林小满')
    await wrapper.get('[name="sourceUrl"]').setValue('not-a-url')
    await wrapper.get('[data-testid="save-case"]').trigger('click')

    expect(wrapper.emitted('save')).toBeUndefined()
    expect(wrapper.get('[role="alert"]').text()).toContain('来源链接格式不正确')
  })

  it('导入的相册照片会回填并在保存时保留', async () => {
    const gallery = ['https://cdn.example.org/photo-1.jpg', 'https://cdn.example.org/photo-2.jpg']
    const wrapper = mount(CaseEditorModal, {
      props: {
        visible: true,
        caseData: {
          personName: '林小满',
          coverImage: 'https://cdn.example.org/cover.jpg',
          gallery,
        },
      },
      global: { components: { FormKit: FormKitStub } },
    })

    expect(wrapper.findAll('[data-testid="gallery-editor"] img')).toHaveLength(2)
    expect(wrapper.get('[data-testid="gallery-editor"]').text()).toContain('2 张')

    await wrapper.get('[data-testid="save-case"]').trigger('click')

    expect(wrapper.emitted('save')?.[0]).toEqual([
      expect.objectContaining({ coverImage: 'https://cdn.example.org/cover.jpg', gallery }),
    ])
  })

  it('展示发布准备清单并在填写后更新状态', async () => {
    api.checkCaseDuplicates.mockReset()
    api.checkCaseDuplicates.mockResolvedValue([])
    const wrapper = mount(CaseEditorModal, {
      props: { visible: true },
      global: { components: { FormKit: FormKitStub }, directives: { permission: () => {} } },
    })
    expect(wrapper.get('[data-testid="publish-checklist"]').text()).toContain('姓名')
    expect(
      wrapper
        .get('[data-testid="publish-checklist"]')
        .findAll('.homeward-checklist-item')
        .find((item) => item.text() === '姓名')!
        .classes(),
    ).not.toContain('is-ready')
    await wrapper.get('[name="personName"]').setValue('林小满')
    expect(
      wrapper
        .get('[data-testid="publish-checklist"]')
        .findAll('.homeward-checklist-item')
        .find((item) => item.text() === '姓名')!
        .classes(),
    ).toContain('is-ready')
    wrapper.unmount()
  })

  it('填写姓名后检查疑似重复案例并可重新检查', async () => {
    await new Promise((resolve) => setTimeout(resolve, 380))
    api.checkCaseDuplicates.mockReset()
    api.checkCaseDuplicates.mockResolvedValue([
      {
        name: 'case-dup',
        title: '寻找林小满',
        personName: '林小满',
        status: 'PUBLISHED',
        score: 60,
        reasons: ['来源链接相同'],
      },
    ])
    const wrapper = mount(CaseEditorModal, {
      props: { visible: true },
      global: { components: { FormKit: FormKitStub }, directives: { permission: () => {} } },
    })
    await wrapper.get('[name="personName"]').setValue('林小满')
    expect(api.checkCaseDuplicates).not.toHaveBeenCalled()
    await new Promise((resolve) => setTimeout(resolve, 380))
    await flushPromises()
    expect(api.checkCaseDuplicates).toHaveBeenCalledWith(
      expect.objectContaining({ personName: '林小满' }),
    )
    const panel = wrapper.get('[data-testid="duplicate-panel"]')
    expect(panel.text()).toContain('寻找林小满')
    expect(panel.text()).toContain('来源链接相同')
    expect(panel.text()).toContain('60')
    // 连续输入只触发一次防抖后的检查（最终内容与上次查询不同）
    await wrapper.get('[name="personName"]').setValue('林小')
    await wrapper.get('[name="personName"]').setValue('林小满二号')
    await new Promise((resolve) => setTimeout(resolve, 380))
    await flushPromises()
    expect(api.checkCaseDuplicates.mock.calls.length).toBe(2)
    const calls = api.checkCaseDuplicates.mock.calls.length
    await wrapper.get('[data-testid="duplicate-recheck"]').trigger('click')
    expect(api.checkCaseDuplicates.mock.calls.length).toBe(calls + 1)
    api.checkCaseDuplicates.mockResolvedValue([])
    await wrapper.get('[data-testid="duplicate-recheck"]').trigger('click')
    await flushPromises()
    expect(wrapper.get('[data-testid="duplicate-panel"]').text()).toContain('未发现相似案例')
    wrapper.unmount()
  })

  it('AI 质检展示建议并可应用标题描述与复制转发文案', async () => {
    api.checkCaseDuplicates.mockReset()
    api.checkCaseDuplicates.mockResolvedValue([])
    api.reviewCaseWithAi.mockReset()
    api.reviewCaseWithAi.mockResolvedValue({
      qualityScore: 82,
      missingFields: ['封面照片'],
      tips: ['补充封面照片'],
      riskWarnings: ['请核对日期'],
      summary: '资料摘要',
      suggestedTitle: '建议标题',
      suggestedDescription: '建议描述',
      shareText: '公益转发文案',
      modelName: 'demo-model',
      aiGenerated: true,
    })
    const writeText = vi.fn(async () => {})
    Object.defineProperty(navigator, 'clipboard', { value: { writeText }, configurable: true })
    const wrapper = mount(CaseEditorModal, {
      props: { visible: true },
      global: { components: { FormKit: FormKitStub }, directives: { permission: () => {} } },
    })
    await wrapper.get('[name="personName"]').setValue('林小满')
    await wrapper.get('[data-testid="ai-review-case"]').trigger('click')
    await flushPromises()
    expect(api.reviewCaseWithAi).toHaveBeenCalledWith(
      expect.objectContaining({ personName: '林小满' }),
    )
    const panel = wrapper.get('[data-testid="ai-review-panel"]')
    expect(panel.text()).toContain('质量分 82')
    expect(panel.text()).toContain('封面照片')
    expect(panel.text()).toContain('请核对日期')
    expect(panel.text()).toContain('资料摘要')
    await wrapper.get('[data-testid="apply-ai-title"]').trigger('click')
    await wrapper.get('[data-testid="apply-ai-description"]').trigger('click')
    expect(wrapper.get('[name="title"]').element).toHaveProperty('value', '建议标题')
    expect(wrapper.get('[name="description"]').element).toHaveProperty('value', '建议描述')
    await wrapper.get('[data-testid="copy-ai-share"]').trigger('click')
    await flushPromises()
    expect(writeText).toHaveBeenCalledWith('公益转发文案')
    expect(wrapper.emitted('save')).toBeUndefined()
    wrapper.unmount()
  })

  it('可以校验、添加和移除相册照片', async () => {
    const wrapper = mount(CaseEditorModal, {
      props: { visible: true, caseData: { personName: '林小满' } },
      global: { components: { FormKit: FormKitStub } },
    })
    const input = wrapper.get('[aria-label="添加照片地址"]')
    const addButton = wrapper.findAll('button').find((button) => button.text() === '添加照片')
    expect(addButton).toBeDefined()

    await input.setValue('not-a-url')
    await addButton!.trigger('click')
    expect(wrapper.text()).toContain('照片地址必须是完整的 http(s) 地址或站内路径')

    await input.setValue('/upload/photo.jpg')
    await addButton!.trigger('click')
    expect(wrapper.findAll('[data-testid="gallery-editor"] img')).toHaveLength(1)

    await wrapper.get('[aria-label="移除第 1 张照片"]').trigger('click')
    expect(wrapper.findAll('[data-testid="gallery-editor"] img')).toHaveLength(0)
  })

  it('封面预览加载失败时显示占位且不清空表单封面地址', async () => {
    const coverImage = 'https://cdn.example.org/broken-cover.jpg'
    const wrapper = mount(CaseEditorModal, {
      props: { visible: true, caseData: { personName: '林小满', coverImage } },
      global: { components: { FormKit: FormKitStub } },
    })

    const previewImg = wrapper.get('.homeward-cover-preview img')
    expect(previewImg.attributes('src')).toBe(coverImage)

    await previewImg.trigger('error')

    expect(wrapper.find('.homeward-cover-preview img').exists()).toBe(false)
    expect(wrapper.get('.homeward-cover-preview').text()).toBe('封面预览加载失败')
    expect(wrapper.get('[name="coverImage"]').element).toHaveProperty('value', coverImage)

    await wrapper.get('[name="coverImage"]').setValue('https://cdn.example.org/new-cover.jpg')
    expect(wrapper.get('.homeward-cover-preview img').attributes('src')).toBe(
      'https://cdn.example.org/new-cover.jpg',
    )

    await wrapper.get('[name="coverImage"]').setValue(coverImage)
    await wrapper.get('.homeward-cover-preview img').trigger('error')
    await wrapper.get('[data-testid="save-case"]').trigger('click')
    expect(wrapper.emitted('save')?.[0]).toEqual([
      expect.objectContaining({ coverImage }),
    ])
  })
})
