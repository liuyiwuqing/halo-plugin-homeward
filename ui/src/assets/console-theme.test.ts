import { readFileSync, readdirSync } from 'node:fs'
import { resolve } from 'node:path'
import { describe, expect, it } from 'vitest'

const uiRoot = process.cwd()
const indexCssPath = resolve(uiRoot, 'src/assets/index.css')
const indexCss = readFileSync(indexCssPath, 'utf8')
const componentsDir = resolve(uiRoot, 'src/components')

// Halo 2.28 实测存在的主机颜色令牌（含状态色与 -foreground 变体）。
const baseTokens = [
  'background',
  'surface',
  'surface-subtle',
  'surface-muted',
  'surface-fill',
  'surface-elevated',
  'overlay',
  'scrim',
  'scrim-strong',
  'foreground',
  'foreground-secondary',
  'foreground-muted',
  'foreground-subtle',
  'foreground-inverse',
  'border',
  'border-strong',
  'input',
  'primary',
  'primary-foreground',
  'ring',
  'neutral',
  'neutral-foreground',
  'danger',
  'danger-foreground',
  'success',
  'success-foreground',
  'warning',
  'warning-foreground',
  'info',
  'info-foreground',
]
const allowedHostTokens = new Set(baseTokens)

function stripComments(css: string) {
  return css.replace(/\/\*[\s\S]*?\*\//g, '')
}

function extractRule(css: string, selector: string) {
  const marker = `${selector} {`
  const start = css.indexOf(marker)
  expect(start, `未找到规则 ${selector}`).toBeGreaterThanOrEqual(0)
  const open = css.indexOf('{', start)
  let depth = 0
  for (let i = open; i < css.length; i += 1) {
    if (css[i] === '{') depth += 1
    else if (css[i] === '}') {
      depth -= 1
      if (depth === 0) return css.slice(open + 1, i)
    }
  }
  throw new Error(`规则 ${selector} 未闭合`)
}

function findRuleRange(css: string, selector: string) {
  const marker = `${selector} {`
  const start = css.indexOf(marker)
  expect(start, `未找到规则 ${selector}`).toBeGreaterThanOrEqual(0)
  const open = css.indexOf('{', start)
  let depth = 0
  for (let i = open; i < css.length; i += 1) {
    if (css[i] === '{') depth += 1
    else if (css[i] === '}') {
      depth -= 1
      if (depth === 0) return { start, end: i }
    }
  }
  throw new Error(`规则 ${selector} 未闭合`)
}

function vueStyleBlocks() {
  return readdirSync(componentsDir)
    .filter((name) => name.endsWith('.vue'))
    .map((name) => ({
      name,
      source: readFileSync(resolve(componentsDir, name), 'utf8'),
    }))
    .map(({ name, source }) => {
      const match = source.match(/<style[^>]*>([\s\S]*?)<\/style>/)
      return { name, style: match ? match[1] : '' }
    })
    .filter((entry) => entry.style.trim().length > 0)
}

describe('Console 主题语义与构建约束', () => {
  it('shell 语义变量全部绑定到宿主标准令牌，且不在全局或规则外定义', () => {
    const shellRange = findRuleRange(indexCss, '.homeward-admin-shell')
    const shellBlock = extractRule(indexCss, '.homeward-admin-shell')

    expect(shellBlock).toContain('--homeward-ink: var(--ui-color-foreground);')
    expect(shellBlock).toContain('--homeward-muted: var(--ui-color-foreground-secondary);')
    expect(shellBlock).toContain('--homeward-line: var(--ui-color-border);')
    expect(shellBlock).toContain('--homeward-line-strong: var(--ui-color-border-strong);')
    expect(shellBlock).toContain('--homeward-canvas: var(--ui-color-background);')
    expect(shellBlock).toContain('--homeward-surface: var(--ui-color-surface);')
    expect(shellBlock).toContain('--homeward-primary: var(--ui-color-primary);')
    expect(shellBlock).toContain(
      '--homeward-primary-soft: color-mix(in oklab, var(--ui-color-primary) 12%, transparent);',
    )
    expect(shellBlock).toContain(
      '--homeward-primary-tint: color-mix(in oklab, var(--ui-color-primary) 8%, var(--ui-color-surface));',
    )
    expect(shellBlock).toContain('--homeward-ring: var(--ui-color-ring);')

    // 不得把 success 当主色、边框、画布或通用柔和底色
    const semanticLines = [
      '--homeward-ink: var(--ui-color-foreground);',
      '--homeward-muted: var(--ui-color-foreground-secondary);',
      '--homeward-line: var(--ui-color-border);',
      '--homeward-canvas: var(--ui-color-background);',
      '--homeward-primary-soft: color-mix(in oklab, var(--ui-color-primary) 12%, transparent);',
    ]
    for (const line of semanticLines) {
      expect(line).not.toContain('success')
    }
    const successLines = shellBlock
      .split('\n')
      .map((line) => line.trim())
      .filter((line) => line.includes('--ui-color-success'))
    expect(successLines).toEqual([
      '--homeward-success: var(--ui-color-success);',
      '--homeward-success-soft: color-mix(in oklab, var(--ui-color-success) 12%, var(--ui-color-surface));',
    ])

    // 所有 --homeward-* 定义都必须落在 .homeward-admin-shell 内
    const definitions = [...indexCss.matchAll(/(--homeward-[\w-]+)\s*:/g)]
    expect(definitions.length).toBeGreaterThan(15)
    const outside = definitions
      .filter((match) => match.index! < shellRange.start || match.index! > shellRange.end)
      .map((match) => match[1])
    expect(outside).toEqual([])
  })

  it('不覆盖宿主全局令牌且只引用 Halo 2.28 实际存在的令牌', () => {
    expect(indexCss).not.toMatch(/--ui-color-[\w-]+\s*:/)
    expect(indexCss).not.toMatch(/^\s*(:root|html|body|\*)\s*(,|\{)/m)

    const usedHostTokens = [
      ...indexCss.matchAll(/--ui-color-([\w-]+)/g),
      ...vueStyleBlocks().flatMap(({ style }) => [...style.matchAll(/--ui-color-([\w-]+)/g)]),
    ].map((match) => match[1])
    expect(usedHostTokens.length).toBeGreaterThan(10)
    const unknownTokens = [...new Set(usedHostTokens)].filter((token) => !allowedHostTokens.has(token))
    expect(unknownTokens).toEqual([])
  })

  it('shell 主表面与交互 hover 使用 primary / surface 语义，而不是 success', () => {
    const cardRule = extractRule(indexCss, '.homeward-metric-card:hover')
    const rowRule = extractRule(indexCss, '.homeward-case-row:hover,\n.homeward-clue-row:hover')
    const tabHoverRule = extractRule(
      indexCss,
      '.homeward-admin-tabs button:hover:not(.is-active)',
    )
    const filterHoverRule = extractRule(indexCss, '.homeward-filter-tabs button:hover')
    const focusCardRule = extractRule(indexCss, '.homeward-focus-card')
    const panelRule = extractRule(indexCss, '.homeward-overview-main,\n.homeward-content-panel')
    const tabsRule = extractRule(indexCss, '.homeward-admin-tabs')

    for (const body of [
      cardRule,
      rowRule,
      tabHoverRule,
      filterHoverRule,
      focusCardRule,
      panelRule,
      tabsRule,
    ]) {
      expect(body).not.toMatch(/success/i)
    }
    expect(cardRule).toContain('var(--homeward-primary-tint)')
    expect(rowRule).toContain('var(--homeward-primary-tint)')
    expect(focusCardRule).toContain('var(--homeward-primary-border)')
  })

  it('指标网格为无空洞的 3×2 布局并覆盖窄屏列数', () => {
    const gridRule = extractRule(indexCss, '.homeward-metric-grid')
    expect(gridRule).toContain('grid-template-columns: repeat(3, minmax(0, 1fr))')

    const firstCardRule = extractRule(indexCss, '.homeward-metric-card:first-child')
    expect(firstCardRule).not.toMatch(/grid-row/)

    expect(indexCss).not.toMatch(/grid-row:\s*1\s*\/\s*span\s*3/)

    const narrowTwoColumns =
      /@container homeward-admin \(max-width: 980px\)[\s\S]*?\.homeward-metric-grid\s*\{[^}]*grid-template-columns:\s*repeat\(2,\s*minmax\(0,\s*1fr\)\)/
    const narrowOneColumn =
      /@container homeward-admin \(max-width: 600px\)[\s\S]*?\.homeward-metric-grid\s*\{[^}]*grid-template-columns:\s*minmax\(0,\s*1fr\)/
    expect(indexCss).toMatch(narrowTwoColumns)
    expect(indexCss).toMatch(narrowOneColumn)
  })

  it('980px 断点提前堆叠 Header / Panel / Overview 标题区并左对齐操作按钮', () => {
    const ruleBlock = /@(?:container homeward-admin|media) \(max-width: 980px\) \{([\s\S]*?)\n\}/g
    const blocks = [...indexCss.matchAll(ruleBlock)].map((match) => match[1])
    expect(blocks.length).toBeGreaterThanOrEqual(2)
    for (const block of blocks) {
      expect(block).toContain('.homeward-admin-header,')
      expect(block).toContain('.homeward-panel-header,')
      expect(block).toContain('.homeward-overview-heading {')
      expect(block).toContain('flex-direction: column;')
      expect(block).toContain('.homeward-admin-header-actions,')
      expect(block).toContain('justify-content: flex-start;')
    }
  })

  it('index.css 与 Vue 样式中不存在裸颜色字面量', () => {
    const literalRules = [
      /#[0-9a-fA-F]{3,8}\b/,
      /\b(?:rgb|rgba|hsl|hsla|hwb|oklch|lab|lch)\(/,
      /\b(white|black|red|blue|green|gray|grey|orange|purple|yellow|silver|maroon|navy|teal|olive|fuchsia|lime|aqua)\b/,
    ]
    const sources = [
      { name: 'index.css', css: indexCss },
      ...vueStyleBlocks().map(({ name, style }) => ({ name, css: style })),
    ]

    for (const { name, css } of sources) {
      const cleaned = stripComments(css)
      const declarations = [...cleaned.matchAll(/(--[\w-]+|[\w-]+)\s*:\s*([^;{}]+);/g)]
      for (const [, property, rawValue] of declarations) {
        const value = rawValue.trim()
        if (property === 'font-family') continue
        for (const pattern of literalRules) {
          expect(
            value,
            `${name} 中 ${property} 使用了颜色字面量：${value}`,
          ).not.toMatch(pattern)
        }
      }
    }
  })

  it('动画 keyframes 带 homeward- 前缀并保留降级动效与焦点环', () => {
    const keyframes = [...indexCss.matchAll(/@keyframes\s+([\w-]+)/g)].map((match) => match[1])
    expect(keyframes.length).toBeGreaterThan(0)
    for (const name of keyframes) {
      expect(name.startsWith('homeward-')).toBe(true)
    }
    expect(indexCss).toContain('prefers-reduced-motion: reduce')
    expect(indexCss).toContain(':focus-visible')
  })

  it('弹窗 scoped 样式使用 border 令牌而不是 surface 色作为边框', () => {
    const scoped = vueStyleBlocks()
    expect(scoped.map(({ name }) => name)).toEqual(
      expect.arrayContaining(['CaseApplicationPanel.vue', 'ClueDetailModal.vue']),
    )
    for (const { name, style } of scoped) {
      expect(style, `${name} 不应以 surface-muted/fill 作为边框色`).not.toMatch(
        /border[^;]*var\(--ui-color-surface-(muted|fill)\)/,
      )
      expect(style, `${name} 应使用 border 令牌`).toMatch(/border[^;]*var\(--ui-color-border\)/)
    }
  })
})
