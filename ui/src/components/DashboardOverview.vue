<script setup lang="ts">
import { computed } from 'vue'
import { VButton } from '@halo-dev/components'
import { utils } from '@halo-dev/ui-shared'
import RiArrowRightLine from '~icons/ri/arrow-right-line'
import RiCheckboxCircleLine from '~icons/ri/checkbox-circle-line'
import RiFileList3Line from '~icons/ri/file-list-3-line'
import RiInboxArchiveLine from '~icons/ri/inbox-archive-line'
import RiRadarLine from '~icons/ri/radar-line'
import type { AutoImportStatus, CaseStatus, ClueStatus, DashboardStats } from '@/type'

const props = defineProps<{
  stats: DashboardStats
  autoImport?: AutoImportStatus | null
  autoImportBusy?: boolean
  autoImportError?: string
}>()

const emit = defineEmits<{
  create: []
  navigate: [
    value:
      { tab: 'cases'; status: 'ALL' | CaseStatus } | { tab: 'clues'; status: 'ALL' | ClueStatus },
  ]
  syncAutoImport: []
}>()

const autoImportSummary = computed(() => props.autoImport?.lastRun ?? null)

function formatTime(value?: string | null) {
  return value ? utils.date.format(value, 'YYYY-MM-DD HH:mm') : ''
}

const publishRate = computed(() => {
  if (!props.stats.totalCases) return 0
  return Math.round((props.stats.publishedCases / props.stats.totalCases) * 100)
})

const metrics = computed(() => [
  {
    label: '案例档案',
    value: props.stats.totalCases,
    detail: '已录入全部寻亲档案',
    icon: RiFileList3Line,
    tone: 'ink',
    target: 'cases' as const,
    status: 'ALL' as const,
  },
  {
    label: '公益展示中',
    value: props.stats.publishedCases,
    detail: `发布率 ${publishRate.value}%`,
    icon: RiRadarLine,
    tone: 'blue',
    target: 'cases' as const,
    status: 'PUBLISHED' as const,
  },
  {
    label: '已经团圆',
    value: props.stats.foundCases,
    detail: '已确认找到失踪人员',
    icon: RiCheckboxCircleLine,
    tone: 'green',
    target: 'cases' as const,
    status: 'FOUND' as const,
  },
  {
    label: '待处理线索',
    value: props.stats.pendingClues,
    detail: props.stats.pendingClues ? '需要尽快核实跟进' : '当前没有积压线索',
    icon: RiInboxArchiveLine,
    tone: 'amber',
    target: 'clues' as const,
    status: 'PENDING' as const,
  },
])
</script>

<template>
  <section class="homeward-overview" aria-labelledby="overview-heading">
    <div class="homeward-overview-main">
      <div class="homeward-overview-heading">
        <div>
          <span class="homeward-eyebrow">工作台</span>
          <h2 id="overview-heading">把每一条信息，送到该去的地方</h2>
          <p>维护寻亲档案、核实访客线索，并确认公益页面展示状态。</p>
        </div>
        <VButton color="primary" @click="emit('create')">录入新案例</VButton>
      </div>

      <div class="homeward-metric-grid">
        <button
          v-for="metric in metrics"
          :key="metric.label"
          :data-testid="`metric-${metric.target}-${metric.tone}`"
          type="button"
          class="homeward-metric-card"
          @click="
            emit(
              'navigate',
              metric.target === 'cases'
                ? { tab: 'cases', status: metric.status }
                : { tab: 'clues', status: metric.status },
            )
          "
        >
          <div :class="['homeward-metric-icon', `is-${metric.tone}`]">
            <component :is="metric.icon" />
          </div>
          <div class="homeward-metric-copy">
            <span>{{ metric.label }}</span>
            <strong>{{ metric.value }}</strong>
            <small>{{ metric.detail }}</small>
          </div>
          <RiArrowRightLine class="homeward-metric-arrow" />
        </button>
      </div>

      <section
        v-if="autoImport !== undefined"
        class="homeward-auto-import"
        aria-label="寻亲网自动导入"
        data-testid="auto-import-panel"
      >
        <div class="homeward-auto-import-head">
          <div>
            <span class="homeward-eyebrow">寻亲网自动导入</span>
            <p v-if="autoImport" class="homeward-auto-import-state">
              <span :class="['homeward-auto-import-badge', autoImport.enabled ? 'is-on' : 'is-off']">
                {{ autoImport.enabled ? '已启用' : '未启用' }}
              </span>
              每 {{ autoImport.intervalMinutes }} 分钟 · 每次最多 {{ autoImport.maxPerRun }} 条 ·
              {{ autoImport.autoPublish ? '导入后自动发布' : '仅生成草稿' }}
            </p>
            <p v-else class="homeward-auto-import-state">状态加载中…</p>
          </div>
          <VButton
            data-testid="auto-import-run"
            color="neutral"
            variant="solid"
            :disabled="autoImportBusy"
            @click="emit('syncAutoImport')"
          >
            {{ autoImportBusy ? '同步中…' : '立即同步' }}
          </VButton>
        </div>
        <div v-if="autoImport" class="homeward-auto-import-meta">
          <p v-if="autoImportSummary" data-testid="auto-import-last-run">
            上次运行：{{ formatTime(autoImportSummary.finishedAt || autoImportSummary.startedAt) }} ·
            导入 {{ autoImportSummary.imported }} 条 · 标记找到 {{ autoImportSummary.markedFound }} 条 ·
            失败 {{ autoImportSummary.failed }} 条
            <span v-if="autoImport.nextRunAt">
              · 下次运行：{{ formatTime(autoImport.nextRunAt) }}</span
            >
          </p>
          <p v-else data-testid="auto-import-last-run">
            尚未执行
            <span v-if="autoImport.nextRunAt">
              · 下次运行：{{ formatTime(autoImport.nextRunAt) }}</span
            >
            <span v-else-if="autoImport.enabled"> · 首次将在 1 分钟内执行</span>
          </p>
          <p v-if="autoImportSummary?.errors?.length" class="homeward-auto-import-error">
            {{ autoImportSummary.errors[0] }}
          </p>
        </div>
        <p v-if="autoImportError" class="homeward-auto-import-error" role="alert">
          {{ autoImportError }}
        </p>
      </section>
    </div>

    <aside class="homeward-focus-card">
      <span class="homeward-eyebrow">今日重点</span>
      <h3>{{ stats.pendingClues ? `${stats.pendingClues} 条线索等待核实` : '线索队列已清空' }}</h3>
      <p>
        {{
          stats.pendingClues
            ? '优先核实联系方式和发现地点，处理过程记得写入备注。'
            : '可以继续补全案例资料，检查待发布档案。'
        }}
      </p>
      <button
        v-if="stats.pendingClues"
        type="button"
        class="homeward-text-action"
        @click="emit('navigate', { tab: 'clues', status: 'PENDING' })"
      >
        处理线索 <RiArrowRightLine />
      </button>
      <button
        v-else
        type="button"
        class="homeward-text-action"
        @click="emit('navigate', { tab: 'cases', status: 'ALL' })"
      >
        查看案例 <RiArrowRightLine />
      </button>
    </aside>
  </section>
</template>
