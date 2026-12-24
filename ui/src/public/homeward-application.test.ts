import { readFileSync } from 'node:fs'
import { resolve } from 'node:path'
import { JSDOM } from 'jsdom'
import { afterEach, describe, expect, it, vi } from 'vitest'

const base = resolve(process.cwd(), '../src/main/resources')
const windows: JSDOM[] = []
const flush = () => new Promise((resolve) => setTimeout(resolve, 0))
afterEach(() => windows.splice(0).forEach((dom) => dom.window.close()))
async function mount(
  enabled = true,
  failure = false,
  options: { ai?: boolean; organize?: () => unknown } = {},
) {
  const dom = new JSDOM(readFileSync(base + '/templates/homeward-application.html', 'utf8'), {
    url: 'https://fixture.invalid/homeward/apply',
    runScripts: 'outside-only',
  })
  windows.push(dom)
  const w = dom.window
  w.fetch = vi.fn(async (url: string, init?: RequestInit) => {
    if (String(url).endsWith('/assist/organize')) {
      return (
        options.organize?.() || {
          ok: true,
          json: async () => ({ text: '整理后的申请说明内容', modelName: 'default' }),
        }
      )
    }
    return init?.method === 'POST'
      ? failure
        ? { ok: false, status: 429, text: async () => JSON.stringify({ detail: '申请提交太频繁' }) }
        : {
            ok: true,
            json: async () => ({ status: 'PENDING', message: '已提交，资料审核前不会公开' }),
          }
      : { ok: true, json: async () => ({ enabled, aiAssistEnabled: options.ai }) }
  }) as unknown as typeof fetch
  w.eval(readFileSync(base + '/static/homeward/homeward-common.js', 'utf8'))
  w.eval(readFileSync(base + '/static/homeward/homeward-application.js', 'utf8'))
  await flush()
  const form = w.document.querySelector<HTMLFormElement>('form')!
  return { w, form, doc: w.document }
}
function fill(form: HTMLFormElement) {
  for (const name of ['personName', 'missingLocation', 'applicantName', 'relationship', 'contact'])
    (form.elements.namedItem(name) as HTMLInputElement).value = '测试资料'
  ;(form.elements.namedItem('description') as HTMLTextAreaElement).value =
    '这是隔离测试提供的足够详细申请情况，不是一份真实的寻亲资料。'
  ;(form.elements.namedItem('consent') as HTMLInputElement).checked = true
}
describe('public applications', () => {
  it('keeps the form hidden while service is closed', async () => {
    const { form, doc } = await mount(false)
    expect(form.hidden).toBe(true)
    expect(doc.querySelector('[data-application-availability]')?.textContent).toContain('暂未开放')
  })
  it('requires consent and submits to the private review queue without echoing sensitive values', async () => {
    const { w, form, doc } = await mount()
    fill(form)
    ;(form.elements.namedItem('consent') as HTMLInputElement).checked = false
    form.dispatchEvent(new w.Event('submit', { cancelable: true }))
    expect(w.fetch).toHaveBeenCalledTimes(1)
    ;(form.elements.namedItem('consent') as HTMLInputElement).checked = true
    form.dispatchEvent(new w.Event('submit', { cancelable: true }))
    await flush()
    expect(w.fetch).toHaveBeenLastCalledWith(
      expect.stringMatching(/\/applications$/),
      expect.objectContaining({ method: 'POST', body: expect.stringContaining('"consent":true') }),
    )
    expect(form.hidden).toBe(true)
    expect((form.elements.namedItem('contact') as HTMLInputElement).value).toBe('')
    expect(doc.querySelector('[data-application-availability]')?.textContent).toContain(
      '审核前不会公开',
    )
  })
  it('retains details after a rejected submission and allows retry', async () => {
    const { w, form, doc } = await mount(true, true)
    fill(form)
    form.dispatchEvent(new w.Event('submit', { cancelable: true }))
    await flush()
    expect(form.hidden).toBe(false)
    expect((form.elements.namedItem('contact') as HTMLInputElement).value).toBe('测试资料')
    expect(doc.querySelector('[data-application-message]')?.textContent).toBe('申请提交太频繁')
    expect(form.querySelector<HTMLButtonElement>('button')?.disabled).toBe(false)
  })
})

describe('application gender, AI organize and success card', () => {
  it('submits optional gender and updates the description counter', async () => {
    const { w, form, doc } = await mount()
    fill(form)
    ;(form.elements.namedItem('gender') as HTMLSelectElement).value = '女'
    const description = form.elements.namedItem('description') as HTMLTextAreaElement
    description.dispatchEvent(new w.Event('input', { bubbles: true }))
    expect(doc.querySelector('[data-application-char-count]')!.textContent).toBe(
      `${description.value.length} / 4000`,
    )
    form.dispatchEvent(new w.Event('submit', { cancelable: true }))
    await flush()
    expect(w.fetch).toHaveBeenLastCalledWith(
      expect.stringMatching(/\/applications$/),
      expect.objectContaining({
        method: 'POST',
        body: expect.stringContaining('"gender":"女"'),
      }),
    )
  })

  it('shows AI organize when enabled and fills editable description without auto submit', async () => {
    const { w, form, doc } = await mount(true, false, { ai: true })
    const aiButton = doc.querySelector<HTMLButtonElement>('[data-application-ai]')!
    expect(aiButton.hidden).toBe(false)
    expect(aiButton.disabled).toBe(true)
    fill(form)
    ;(form.elements.namedItem('gender') as HTMLSelectElement).value = '女'
    const description = form.elements.namedItem('description') as HTMLTextAreaElement
    description.dispatchEvent(new w.Event('input', { bubbles: true }))
    expect(aiButton.disabled).toBe(false)

    aiButton.click()
    await flush()
    const call = vi
      .mocked(w.fetch)
      .mock.calls.find(([url]) => String(url).endsWith('/assist/organize'))!
    expect(call).toBeDefined()
    const body = JSON.parse(String(call[1]?.body))
    expect(body).toMatchObject({
      kind: 'application',
      personName: '测试资料',
      missingLocation: '测试资料',
    })
    expect(body).not.toHaveProperty('gender')
    expect(body.content).toContain('足够详细')
    expect(description.value).toBe('整理后的申请说明内容')
    expect(doc.querySelector('[data-application-char-count]')!.textContent).toBe('10 / 4000')
    expect(doc.querySelector('[data-application-message]')!.textContent).toContain('已整理')
    expect(
      vi
        .mocked(w.fetch)
        .mock.calls.some(([url, init]) => String(url).endsWith('/applications') && init?.method === 'POST'),
    ).toBe(false)
  })

  it('hides AI organize when disabled and keeps description on AI failure', async () => {
    const hidden = await mount()
    expect(hidden.doc.querySelector<HTMLButtonElement>('[data-application-ai]')!.hidden).toBe(true)

    const { w, form, doc } = await mount(true, false, {
      ai: true,
      organize: () => ({
        ok: false,
        status: 429,
        text: async () => JSON.stringify({ detail: 'AI 整理请求太频繁，请稍后再试' }),
      }),
    })
    fill(form)
    const description = form.elements.namedItem('description') as HTMLTextAreaElement
    description.dispatchEvent(new w.Event('input', { bubbles: true }))
    doc.querySelector<HTMLButtonElement>('[data-application-ai]')!.click()
    await flush()
    expect(doc.querySelector('[data-application-message]')!.textContent).toContain('太频繁')
    expect(description.value).toContain('足够详细')
    expect(
      vi
        .mocked(w.fetch)
        .mock.calls.some(([url, init]) => String(url).endsWith('/applications') && init?.method === 'POST'),
    ).toBe(false)
  })

  it('shows a clear success card with next-step links after submission', async () => {
    const { w, form, doc } = await mount()
    fill(form)
    form.dispatchEvent(new w.Event('submit', { cancelable: true }))
    await flush()
    const success = doc.querySelector<HTMLElement>('[data-application-success]')!
    expect(success.hidden).toBe(false)
    expect(success.textContent).toContain('申请已提交')
    expect(success.textContent).toContain('审核前不会公开')
    expect(success.querySelector('a[href="/homeward"]')).not.toBeNull()
    expect(success.querySelector('a[href="/homeward/receipts"]')).not.toBeNull()
  })
})
