<script setup lang="ts">
import { computed, reactive, ref, watch } from 'vue'
import { VButton, VModal } from '@halo-dev/components'
import { utils } from '@halo-dev/ui-shared'
import RiCheckboxCircleLine from '~icons/ri/checkbox-circle-line'
import RiClipboardLine from '~icons/ri/clipboard-line'
import RiFileTextLine from '~icons/ri/file-text-line'
import RiMapPin2Line from '~icons/ri/map-pin-2-line'
import RiPhoneLine from '~icons/ri/phone-line'
import RiSparkling2Line from '~icons/ri/sparkling-2-line'
import RiTimeLine from '~icons/ri/time-line'
import RiUser3Line from '~icons/ri/user-3-line'
import { analyzeClueWithAi } from '@/api'
import type { ClueAiInsight, ClueReportVO, ClueStatus } from '@/type'

const props = defineProps<{
  visible: boolean
  clue: ClueReportVO
  saving?: boolean
  error?: string
}>()

const emit = defineEmits<{
  close: []
  save: [value: { status: ClueStatus; processNote?: string }]
  updated: [value: ClueReportVO]
}>()

const form = reactive<{ status: ClueStatus; processNote: string }>({
  status: 'PENDING',
  processNote: '',
})
const validationError = ref('')
const aiLoading = ref(false)
const aiError = ref('')
const aiMessage = ref('')
const copyMessage = ref('')
const aiOverride = ref<Partial<ClueReportVO>>({})
const displayedError = computed(() => validationError.value || props.error)
const viewClue = computed<ClueReportVO>(() => ({ ...props.clue, ...aiOverride.value }))
const history = computed(() => {
  if (props.clue.processingHistory?.length) return [...props.clue.processingHistory].reverse()
  if (
    props.clue.processNote ||
    props.clue.handler ||
    (props.clue.status && props.clue.status !== 'PENDING')
  ) {
    return [
      {
        status: props.clue.status,
        handler: props.clue.handler,
        processNote: props.clue.processNote,
        processedAt: props.clue.updatedAt,
        legacy: true,
      },
    ]
  }
  return []
})

const statusOptions: Array<{ value: ClueStatus; label: string; hint: string }> = [
  { value: 'PENDING', label: '待处理', hint: '尚未开始核实' },
  { value: 'CONTACTED', label: '已联系', hint: '已与提交人沟通' },
  { value: 'RESOLVED', label: '已解决', hint: '线索已完成闭环' },
  { value: 'INVALID', label: '无效线索', hint: '信息无法采用' },
]

const priorityLabels: Record<string, string> = {
  HIGH: '高优先级',
  MEDIUM: '中优先级',
  LOW: '低优先级',
}

const currentStatus = computed(
  () => statusOptions.find((item) => item.value === form.status) || statusOptions[0],
)

watch(
  () => [props.visible, props.clue] as const,
  () => {
    form.status = props.clue.status || 'PENDING'
    form.processNote = ''
    validationError.value = ''
    aiError.value = ''
    aiMessage.value = ''
    copyMessage.value = ''
    aiOverride.value = {}
  },
  { immediate: true },
)

function submit() {
  if (props.saving) return
  if (form.processNote.length > 2000) {
    validationError.value = '处理备注不能超过 2000 个字符'
    return
  }
  validationError.value = ''
  emit('save', { status: form.status, processNote: form.processNote.trim() || undefined })
}

function statusLabel(status?: ClueStatus) {
  return statusOptions.find((item) => item.value === status)?.label || '未知状态'
}

function close() {
  if (!props.saving) emit('close')
}

function formatSubmittedAt(value?: string) {
  return value ? utils.date.format(value, 'YYYY-MM-DD HH:mm') : '未知'
}

async function runAiAnalysis() {
  if (!props.clue.name || aiLoading.value) return
  aiLoading.value = true
  aiError.value = ''
  aiMessage.value = ''
  try {
    const insight: ClueAiInsight = await analyzeClueWithAi(props.clue.name)
    const patch: Partial<ClueReportVO> = {
      aiSummary: insight.summary,
      aiTags: insight.tags,
      aiPriority: insight.priority,
      aiSuggestedReply: insight.suggestedReply,
      aiSuggestedProcessNote: insight.suggestedProcessNote,
      aiAnalyzedAt: insight.analyzedAt,
      aiModelName: insight.modelName,
    }
    aiOverride.value = patch
    const updated: ClueReportVO = { ...props.clue, ...patch }
    emit('updated', updated)
    aiMessage.value = 'AI 分析已更新，结果仅供参考。'
  } catch (value) {
    const detail = (value as { response?: { data?: { detail?: string } } })?.response?.data?.detail
    aiError.value =
      detail || (value instanceof Error ? value.message : 'AI 分析失败，请检查 AI 配置')
  } finally {
    aiLoading.value = false
  }
}

function applySuggestedNote() {
  if (!viewClue.value.aiSuggestedProcessNote) return
  form.processNote = viewClue.value.aiSuggestedProcessNote.slice(0, 2000)
  validationError.value = ''
  aiMessage.value = '已填入建议处理备注，可继续修改后保存。'
}

async function copyText(text: string | undefined, success: string, fallback: string) {
  if (!text) return
  copyMessage.value = ''
  try {
    if (!navigator.clipboard?.writeText) throw new Error('Clipboard unavailable')
    await navigator.clipboard.writeText(text)
    copyMessage.value = success
  } catch {
    copyMessage.value = fallback
  }
}

function copyContact() {
  copyText(viewClue.value.contact, '联系方式已复制。', '复制失败，请手动选择联系方式。')
}

function copySuggestedReply() {
  copyText(viewClue.value.aiSuggestedReply, '建议回复已复制。', '复制失败，请手动复制建议回复。')
}
</script>

<template>
  <VModal
    class="homeward-clue-modal"
    :width="820"
    title="线索详情"
    :centered="false"
    :layer-closable="false"
    :body-class="['homeward-clue-modal-body']"
    @close="close"
  >
    <section
      class="homeward-clue-detail"
      role="dialog"
      aria-modal="true"
      aria-labelledby="homeward-clue-detail-title"
    >
      <header class="homeward-clue-detail-header">
        <div class="homeward-clue-title-block">
          <span class="homeward-eyebrow">关联案例</span>
          <div class="homeward-clue-title-row">
            <h2 id="homeward-clue-detail-title">{{ viewClue.caseTitle || '未关联案例' }}</h2>
            <span :class="['homeward-clue-current-status', `is-${form.status.toLowerCase()}`]">
              <span aria-hidden="true"></span>
              {{ currentStatus.label }}
            </span>
          </div>
          <p>核对访客信息与线索内容，再记录本次处理结论。</p>
        </div>
      </header>

      <dl class="homeward-clue-meta" aria-label="线索提交信息">
        <div class="homeward-clue-meta-item">
          <span class="homeward-clue-meta-icon" aria-hidden="true"><RiUser3Line /></span>
          <div>
            <dt>提交人</dt>
            <dd>
              {{ viewClue.submitterName || '匿名访客' }}
              <span v-if="viewClue.submitterRole" class="homeward-info-chip">
                {{ viewClue.submitterRole }}
              </span>
            </dd>
          </div>
        </div>
        <div class="homeward-clue-meta-item">
          <span class="homeward-clue-meta-icon" aria-hidden="true"><RiPhoneLine /></span>
          <div>
            <dt>联系方式</dt>
            <dd class="is-contact">
              {{ viewClue.contact || '未填写' }}
              <button
                v-if="viewClue.contact"
                type="button"
                class="homeward-inline-copy"
                data-testid="copy-clue-contact"
                @click="copyContact"
              >
                <RiClipboardLine aria-hidden="true" /> 复制
              </button>
            </dd>
          </div>
        </div>
        <div class="homeward-clue-meta-item">
          <span class="homeward-clue-meta-icon" aria-hidden="true"><RiMapPin2Line /></span>
          <div>
            <dt>发现地点</dt>
            <dd>{{ viewClue.location || '未填写' }}</dd>
          </div>
        </div>
        <div class="homeward-clue-meta-item">
          <span class="homeward-clue-meta-icon" aria-hidden="true"><RiTimeLine /></span>
          <div>
            <dt>提交时间</dt>
            <dd>
              <time :datetime="viewClue.submittedAt">{{
                formatSubmittedAt(viewClue.submittedAt)
              }}</time>
            </dd>
          </div>
        </div>
      </dl>
      <p v-if="copyMessage" class="homeward-copy-message" role="status">{{ copyMessage }}</p>

      <section class="homeward-clue-content" aria-labelledby="homeward-clue-content-title">
        <header class="homeward-clue-section-heading">
          <span class="homeward-clue-section-icon" aria-hidden="true"><RiFileTextLine /></span>
          <div>
            <h3 id="homeward-clue-content-title">线索内容</h3>
            <p>访客提交的原始描述</p>
          </div>
        </header>
        <p class="homeward-clue-content-copy">{{ viewClue.content || '访客未填写具体内容' }}</p>
      </section>

      <section class="homeward-ai-panel homeward-clue-ai-panel" data-testid="ai-clue-panel">
        <div class="homeward-ai-head">
          <div>
            <strong><RiSparkling2Line aria-hidden="true" /> AI 线索分析</strong>
            <p>提取摘要、标签与优先级，结果仅供参考。</p>
          </div>
          <VButton
            data-testid="analyze-clue-ai"
            color="neutral"
            variant="solid"
            size="sm"
            v-permission="['plugin:homeward:console:manage']"
            :disabled="aiLoading || saving || !viewClue.name"
            :loading="aiLoading"
            @click="runAiAnalysis"
          >
            {{ aiLoading ? '分析中…' : viewClue.aiSummary ? '重新分析' : 'AI 分析线索' }}
          </VButton>
        </div>
        <p v-if="aiError" class="homeward-form-error" role="alert">{{ aiError }}</p>
        <template
          v-if="
            viewClue.aiSummary ||
            viewClue.aiTags?.length ||
            viewClue.aiPriority ||
            viewClue.aiSuggestedReply ||
            viewClue.aiSuggestedProcessNote
          "
        >
          <div v-if="viewClue.aiPriority" class="homeward-ai-priority">
            <span :class="['homeward-priority-badge', `is-${viewClue.aiPriority.toLowerCase()}`]">
              {{ priorityLabels[viewClue.aiPriority] || viewClue.aiPriority }}
            </span>
          </div>
          <div v-if="viewClue.aiSummary" class="homeward-ai-summary">
            <strong>线索摘要</strong>
            <p>{{ viewClue.aiSummary }}</p>
          </div>
          <div v-if="viewClue.aiTags?.length" class="homeward-ai-chips">
            <span v-for="tag in viewClue.aiTags" :key="tag">{{ tag }}</span>
          </div>
          <div v-if="viewClue.aiSuggestedProcessNote" class="homeward-ai-suggestion">
            <div>
              <small>建议处理备注</small>
              <p>{{ viewClue.aiSuggestedProcessNote }}</p>
            </div>
            <button type="button" data-testid="fill-clue-note" @click="applySuggestedNote">
              填入处理备注
            </button>
          </div>
          <div v-if="viewClue.aiSuggestedReply" class="homeward-ai-suggestion">
            <div>
              <small>建议回复</small>
              <p>{{ viewClue.aiSuggestedReply }}</p>
            </div>
            <button type="button" data-testid="copy-clue-reply" @click="copySuggestedReply">
              复制建议回复
            </button>
          </div>
          <p v-if="viewClue.aiAnalyzedAt" class="homeward-ai-message">
            分析模型：{{ viewClue.aiModelName || '默认' }} ·
            {{ formatSubmittedAt(viewClue.aiAnalyzedAt) }}
          </p>
        </template>
        <p v-if="aiMessage" class="homeward-ai-message" role="status">{{ aiMessage }}</p>
      </section>

      <section v-if="history.length" class="homeward-clue-history" aria-label="处理记录">
        <h3>处理记录</h3>
        <ol>
          <li v-for="(record, index) in history" :key="index">
            <div>
              <strong>{{ statusLabel(record.status) }}</strong>
              <span>{{ record.handler || '未记录处理人' }}</span>
              <time :datetime="record.processedAt">{{
                formatSubmittedAt(record.processedAt)
              }}</time>
              <small v-if="record.legacy">旧版保留记录</small>
            </div>
            <p>{{ record.processNote || '未填写备注' }}</p>
          </li>
        </ol>
      </section>

      <section class="homeward-clue-workflow" aria-labelledby="homeward-clue-workflow-title">
        <header class="homeward-clue-section-heading">
          <span class="homeward-clue-section-icon" aria-hidden="true"
            ><RiCheckboxCircleLine
          /></span>
          <div>
            <h3 id="homeward-clue-workflow-title">处理结论</h3>
            <p>确认当前状态，并留下核实依据</p>
          </div>
        </header>
        <div class="homeward-status-options" role="group" aria-label="线索处理状态">
          <button
            v-for="option in statusOptions"
            :key="option.value"
            :data-testid="`clue-status-${option.value.toLowerCase()}`"
            type="button"
            :class="{ 'is-active': form.status === option.value }"
            :aria-pressed="form.status === option.value"
            :disabled="saving"
            @click="form.status = option.value"
          >
            <span>{{ option.label }}</span>
            <small>{{ option.hint }}</small>
          </button>
        </div>
        <FormKit
          v-model="form.processNote"
          type="textarea"
          name="processNote"
          label="本次处理备注"
          help="每次保存会新增一条记录，处理人由当前登录账号自动记录；最多 2000 个字符"
          :maxlength="2000"
          :disabled="saving"
          outer-class="homeward-form-field homeward-textarea-field homeward-clue-note-field"
          :rows="4"
          :auto-height="true"
        />
      </section>

      <p v-if="displayedError" class="homeward-form-error" role="alert">{{ displayedError }}</p>
    </section>
    <template #footer>
      <VButton color="neutral" variant="solid" :disabled="saving" @click="close">取消</VButton>
      <VButton
        data-testid="save-clue"
        color="primary"
        :disabled="saving"
        :loading="saving"
        @click="submit"
      >
        {{ saving ? '保存中' : '保存处理结果' }}
      </VButton>
    </template>
  </VModal>
</template>

<style scoped>
.homeward-clue-history {
  margin-top: 16px;
  border-top: 1px solid var(--ui-color-border);
  padding-top: 18px;
}
.homeward-clue-history h3 {
  font-weight: 600;
  margin-bottom: 12px;
}
.homeward-clue-history ol {
  display: grid;
  gap: 14px;
  list-style: none;
  margin: 0;
  padding: 0;
}
.homeward-clue-history li {
  border-left: 2px solid var(--ui-color-info);
  padding-left: 12px;
}
.homeward-clue-history li > div {
  display: flex;
  flex-wrap: wrap;
  gap: 6px 12px;
  font-size: 12px;
  color: var(--ui-color-foreground-muted);
}
.homeward-clue-history strong {
  color: var(--ui-color-foreground-secondary);
}
.homeward-clue-history p {
  margin: 6px 0 0;
  white-space: pre-wrap;
  overflow-wrap: anywhere;
}
</style>
