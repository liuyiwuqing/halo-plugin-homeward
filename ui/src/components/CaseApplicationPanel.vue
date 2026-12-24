<script setup lang="ts">
import { onMounted, ref, watch } from 'vue'
import { VButton, VEmpty, VLoading, VModal, VPagination } from '@halo-dev/components'
import { utils } from '@halo-dev/ui-shared'
import RiClipboardLine from '~icons/ri/clipboard-line'
import RiSparkling2Line from '~icons/ri/sparkling-2-line'
import {
  listApplications,
  reviewApplication,
  reviewApplicationWithAi,
  type CaseApplication,
  type ApplicationStatus,
} from '@/api/applications'
import type { ApplicationAiReview } from '@/type'

const props = defineProps<{ initialStatus?: string }>()
const emit = defineEmits<{ created: [] }>()
const items = ref<CaseApplication[]>([])
const page = ref(1)
const size = ref(20)
const total = ref(0)
const status = ref(props.initialStatus ?? 'PENDING')
const loading = ref(false)
const busy = ref(false)
const error = ref('')
const reviewError = ref('')
const message = ref('')
const selected = ref<CaseApplication | null>(null)
const note = ref('')
const aiLoading = ref(false)
const aiError = ref('')
const aiMessage = ref('')
const copyMessage = ref('')
let sequence = 0
const labels: Record<ApplicationStatus, string> = {
  PENDING: '待审核',
  CONVERTING: '待恢复草稿创建',
  ACCEPTED: '已转为草稿',
  REJECTED: '未采纳',
}
const filterOptions: Array<{ value: string; label: string }> = [
  { value: 'PENDING', label: '待审核' },
  { value: 'CONVERTING', label: '待恢复草稿创建' },
  { value: 'ACCEPTED', label: '已转为草稿' },
  { value: 'REJECTED', label: '未采纳' },
  { value: '', label: '全部' },
]
function problem(value: unknown) {
  const detail = (value as { response?: { data?: { detail?: string } } })?.response?.data?.detail
  return detail || (value instanceof Error ? value.message : '操作失败，请重试')
}
async function load() {
  const id = ++sequence
  loading.value = true
  error.value = ''
  try {
    const result = await listApplications({
      page: page.value,
      size: size.value,
      ...(status.value ? { status: status.value } : {}),
    })
    if (id !== sequence) return
    const last = Math.max(1, Math.ceil(result.total / size.value))
    if (page.value > last) {
      page.value = last
      await load()
      return
    }
    items.value = result.items
    total.value = result.total
  } catch (value) {
    if (id === sequence) {
      error.value = problem(value)
      items.value = []
      total.value = 0
    }
  } finally {
    if (id === sequence) loading.value = false
  }
}
function select(item: CaseApplication) {
  selected.value = item
  note.value = item.spec.reviewNote || ''
  reviewError.value = ''
  aiError.value = ''
  aiMessage.value = ''
  copyMessage.value = ''
}
async function review(action: 'accept' | 'reject') {
  if (!selected.value || busy.value) return
  busy.value = true
  reviewError.value = ''
  try {
    await reviewApplication(selected.value.metadata.name, action, note.value)
    selected.value = null
    message.value =
      action === 'accept'
        ? '已创建草稿，请到寻亲案例核对内容、隐私和授权后发布。'
        : '申请已标记为未采纳。'
    if (action === 'accept') emit('created')
    await load()
  } catch (value) {
    reviewError.value = problem(value)
  } finally {
    busy.value = false
  }
}
function filter() {
  page.value = 1
  void load()
}
function paginate(value: { page: number; size: number }) {
  page.value = value.page
  size.value = value.size
  void load()
}
async function runAiReview() {
  if (!selected.value || aiLoading.value) return
  const name = selected.value.metadata.name
  aiLoading.value = true
  aiError.value = ''
  aiMessage.value = ''
  try {
    const review = await reviewApplicationWithAi(name)
    if (!selected.value || selected.value.metadata.name !== name) return
    applyAiReview(review)
    aiMessage.value = 'AI 预审已更新，结果仅供参考，请人工核实。'
  } catch (value) {
    aiError.value = problem(value)
  } finally {
    aiLoading.value = false
  }
}
function applyAiReview(review: ApplicationAiReview | undefined) {
  if (!review || !selected.value) return
  const spec = {
    ...selected.value.spec,
    aiSummary: review.summary,
    aiTags: review.tags,
    aiRiskWarnings: review.riskWarnings,
    aiDuplicateHints: review.duplicateHints,
    aiSuggestedNote: review.suggestedNote,
    aiSuggestedReply: review.suggestedReply,
    aiAnalyzedAt: review.analyzedAt,
    aiModelName: review.modelName,
  }
  const updated = { ...selected.value, spec }
  selected.value = updated
  items.value = items.value.map((item) =>
    item.metadata.name === updated.metadata.name ? updated : item,
  )
}
function applySuggestedNote() {
  if (selected.value?.spec.aiSuggestedNote) {
    note.value = selected.value.spec.aiSuggestedNote
    aiMessage.value = '已填入建议审核备注，可继续修改。'
  }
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
  if (!selected.value?.spec.contact) return
  copyMessage.value = ''
  copyText(selected.value.spec.contact, '联系方式已复制。', '复制失败，请手动选择联系方式。')
}
function copySuggestedReply() {
  copyText(selected.value?.spec.aiSuggestedReply, '建议回复已复制。', '复制失败，请手动复制建议回复。')
}
watch(
  () => props.initialStatus,
  (value) => {
    if (value !== undefined && value !== status.value) {
      status.value = value
      filter()
    }
  },
)
onMounted(load)
</script>
<template>
  <section class="homeward-content-panel application-panel" :aria-busy="loading">
    <header class="homeward-panel-header">
      <div>
        <span class="homeward-eyebrow">访客申请</span>
        <h2>寻亲申请</h2>
        <p>先联系申请人核实资料与发布授权；转成草稿后仍须人工核对。</p>
      </div>
      <VButton color="neutral" variant="solid" :disabled="loading" @click="load">刷新</VButton>
    </header>
    <div class="homeward-list-toolbar application-toolbar">
      <label class="homeward-select-field">
        <span>审核状态</span>
        <select v-model="status" aria-label="审核状态" @change="filter">
          <option v-for="option in filterOptions" :key="option.value" :value="option.value">
            {{ option.label }}
          </option>
        </select>
      </label>
      <span class="homeward-panel-count">{{ loading ? '正在加载…' : `共 ${total} 条申请` }}</span>
    </div>
    <p v-if="message" class="homeward-panel-message" role="status">{{ message }}</p>
    <p v-if="error" class="homeward-form-error" role="alert">{{ error }}</p>
    <div v-if="loading" class="homeward-loading-state" role="status">
      <VLoading />
      <p>正在加载申请…</p>
    </div>
    <template v-else-if="!error">
      <VEmpty
        v-if="!items.length"
        title="当前没有匹配的申请"
        description="新的寻亲申请提交后会出现在这里。"
      />
      <ul v-else class="application-list">
        <li v-for="item in items" :key="item.metadata.name">
          <div class="homeward-application-item">
            <div class="homeward-application-item-head">
              <strong>{{ item.spec.personName }}</strong>
              <span
                :class="['homeward-status-badge', `is-${item.spec.status.toLowerCase()}`]"
              >
                {{ labels[item.spec.status] }}
              </span>
              <span v-if="item.spec.gender" class="homeward-info-chip">{{ item.spec.gender }}</span>
            </div>
            <p>{{ item.spec.missingDate || '时间待补充' }} · {{ item.spec.missingLocation }}</p>
            <small>{{ utils.date.format(item.spec.submittedAt, 'YYYY-MM-DD HH:mm') }}</small>
            <p v-if="item.spec.aiSummary" class="homeward-ai-summary">
              {{ item.spec.aiSummary }}
            </p>
          </div>
          <VButton color="primary" variant="solid" size="sm" @click="select(item)">查看申请</VButton>
        </li>
      </ul>
      <VPagination
        v-if="total > 0"
        :page="page"
        :size="size"
        :total="total"
        :size-options="[10, 20, 50]"
        @change="paginate"
      />
    </template>

    <VModal
      v-if="selected"
      title="核实寻亲申请"
      :width="820"
      :layer-closable="false"
      @close="!busy && (selected = null)"
    >
      <div class="application-detail">
        <div class="application-detail-head">
          <div>
            <span class="homeward-eyebrow">寻亲资料</span>
            <h3>{{ selected.spec.personName }}</h3>
          </div>
          <span :class="['homeward-status-badge', `is-${selected.spec.status.toLowerCase()}`]">
            {{ labels[selected.spec.status] }}
          </span>
        </div>
        <p class="application-brief">
          {{ selected.spec.missingDate || '时间待补充' }} · {{ selected.spec.missingLocation }}
          <template v-if="selected.spec.gender"> · {{ selected.spec.gender }}</template>
        </p>
        <p class="application-description">{{ selected.spec.description }}</p>
        <p v-if="selected.spec.sourceUrl" class="application-source">
          资料来源：{{ selected.spec.sourceUrl }}
        </p>
        <section class="application-private">
          <h4>私密联系信息</h4>
          <p>
            {{ selected.spec.applicantName }} · {{ selected.spec.relationship }} ·
            <span class="application-contact">{{ selected.spec.contact }}</span>
            <button
              type="button"
              class="homeward-inline-copy"
              data-testid="copy-application-contact"
              @click="copyContact"
            >
              <RiClipboardLine aria-hidden="true" /> 复制
            </button>
          </p>
          <p v-if="copyMessage" class="homeward-copy-message" role="status">{{ copyMessage }}</p>
          <p>资料授权确认：{{ utils.date.format(selected.spec.consentAt, 'YYYY-MM-DD HH:mm') }}</p>
          <p v-if="selected.spec.handler">处理人：{{ selected.spec.handler }}</p>
          <p v-if="selected.spec.draftName">已创建草稿，请到“寻亲案例”核对后发布。</p>
        </section>

        <section class="homeward-ai-panel application-ai-panel" data-testid="ai-application-panel">
          <div class="homeward-ai-head">
            <div>
              <strong><RiSparkling2Line aria-hidden="true" /> AI 预审</strong>
              <p>汇总摘要、风险与疑似重复案例，结果仅供参考。</p>
            </div>
            <VButton
              data-testid="ai-review-application"
              color="neutral"
              variant="solid"
              size="sm"
              v-permission="['plugin:homeward:console:manage']"
              :disabled="aiLoading || busy"
              :loading="aiLoading"
              @click="runAiReview"
            >
              {{ aiLoading ? '预审中…' : selected.spec.aiSummary ? '重新预审' : 'AI 预审' }}
            </VButton>
          </div>
          <p v-if="aiError" class="homeward-form-error" role="alert">{{ aiError }}</p>
          <template v-if="selected.spec.aiSummary || selected.spec.aiTags?.length || selected.spec.aiRiskWarnings?.length || selected.spec.aiDuplicateHints?.length || selected.spec.aiSuggestedNote || selected.spec.aiSuggestedReply">
            <div v-if="selected.spec.aiSummary" class="homeward-ai-summary">
              <strong>预审摘要</strong>
              <p>{{ selected.spec.aiSummary }}</p>
            </div>
            <div v-if="selected.spec.aiTags?.length" class="homeward-ai-chips">
              <span v-for="tag in selected.spec.aiTags" :key="tag">{{ tag }}</span>
            </div>
            <div v-if="selected.spec.aiRiskWarnings?.length" class="homeward-ai-list is-risk">
              <strong>风险提示</strong>
              <ul>
                <li v-for="warning in selected.spec.aiRiskWarnings" :key="warning">
                  {{ warning }}
                </li>
              </ul>
            </div>
            <div v-if="selected.spec.aiDuplicateHints?.length" class="homeward-ai-list">
              <strong>疑似重复案例</strong>
              <ul>
                <li v-for="hint in selected.spec.aiDuplicateHints" :key="hint">{{ hint }}</li>
              </ul>
            </div>
            <div v-if="selected.spec.aiSuggestedNote" class="homeward-ai-suggestion">
              <div>
                <small>建议审核备注</small>
                <p>{{ selected.spec.aiSuggestedNote }}</p>
              </div>
              <button type="button" data-testid="apply-application-ai-note" @click="applySuggestedNote">
                填入审核备注
              </button>
            </div>
            <div v-if="selected.spec.aiSuggestedReply" class="homeward-ai-suggestion">
              <div>
                <small>建议回复申请人</small>
                <p>{{ selected.spec.aiSuggestedReply }}</p>
              </div>
              <button
                type="button"
                data-testid="copy-application-ai-reply"
                @click="copySuggestedReply"
              >
                复制建议回复
              </button>
            </div>
            <p v-if="selected.spec.aiAnalyzedAt" class="homeward-ai-message">
              分析模型：{{ selected.spec.aiModelName || '默认' }} ·
              {{ utils.date.format(selected.spec.aiAnalyzedAt, 'YYYY-MM-DD HH:mm') }}
            </p>
          </template>
          <p v-if="aiMessage" class="homeward-ai-message" role="status">{{ aiMessage }}</p>
        </section>

        <FormKit
          v-model="note"
          type="textarea"
          name="reviewNote"
          label="审核备注（仅后台可见）"
          :maxlength="2000"
          :disabled="busy || !['PENDING', 'CONVERTING'].includes(selected.spec.status)"
        />
        <p v-if="reviewError" role="alert">{{ reviewError }}</p>
      </div>
      <template #footer>
        <VButton :disabled="busy" @click="selected = null">关闭</VButton>
        <VButton
          v-if="selected.spec.status === 'PENDING'"
          v-permission="['plugin:homeward:console:manage']"
          :disabled="busy"
          @click="review('reject')"
        >
          未采纳
        </VButton>
        <VButton
          v-if="['PENDING', 'CONVERTING'].includes(selected.spec.status)"
          v-permission="['plugin:homeward:console:manage']"
          color="primary"
          :loading="busy"
          :disabled="busy"
          @click="review('accept')"
        >
          {{ selected.spec.status === 'CONVERTING' ? '重试创建草稿' : '已核实，转为草稿' }}
        </VButton>
      </template>
    </VModal>
  </section>
</template>
<style scoped>
.application-toolbar {
  align-items: center;
}
.homeward-select-field {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  color: var(--ui-color-foreground-secondary);
  font-size: 13px;
}
.homeward-select-field select {
  padding: 8px 10px;
  border: 1px solid var(--ui-color-border);
  border-radius: 9px;
  background: var(--ui-color-surface);
  color: var(--ui-color-foreground);
  font: inherit;
}
.homeward-select-field select:focus-visible,
.homeward-inline-copy:focus-visible {
  border-color: var(--ui-color-primary);
  outline: 2px solid var(--ui-color-ring, var(--ui-color-primary));
  outline-offset: 2px;
}
.application-list {
  list-style: none;
  margin: 0;
  padding: 0 4px 8px;
}
.application-list li {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 20px;
  border-bottom: 1px solid var(--ui-color-border);
  padding: 18px 0;
}
.application-list li:hover {
  background: color-mix(in oklab, var(--ui-color-primary) 4%, transparent);
}
.application-list li:last-child {
  border-bottom: 0;
}
.application-list p {
  margin: 6px 0;
}
.homeward-application-item {
  min-width: 0;
}
.homeward-application-item-head {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
}
.homeward-application-item p {
  overflow-wrap: anywhere;
}
.application-detail {
  padding: 20px 24px;
  line-height: 1.75;
  overflow-wrap: anywhere;
  display: grid;
  gap: 14px;
}
.application-detail-head {
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
  gap: 12px;
}
.application-detail h3 {
  margin: 0;
  font-size: 20px;
}
.application-description {
  white-space: pre-wrap;
  margin: 0;
}
.application-source {
  color: var(--ui-color-foreground-secondary);
  font-size: 13px;
  margin: 0;
}
.application-private {
  border: 1px solid var(--ui-color-border);
  border-radius: 12px;
  padding: 12px 14px;
  background: color-mix(in oklab, var(--ui-color-surface-muted) 40%, var(--ui-color-surface));
}
.application-private h4 {
  margin: 0 0 6px;
}
.application-private p {
  margin: 4px 0;
  font-size: 13px;
}
.homeward-inline-copy {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  margin-left: 8px;
  border: 1px solid var(--ui-color-border);
  border-radius: 7px;
  background: var(--ui-color-surface);
  color: var(--ui-color-foreground-secondary);
  padding: 2px 8px;
  font: inherit;
  font-size: 12px;
  cursor: pointer;
}
.homeward-inline-copy svg {
  width: 13px;
  height: 13px;
}
.homeward-copy-message {
  color: var(--ui-color-success);
}
@media (max-width: 560px) {
  .application-list {
    padding: 0 16px 8px;
  }
  .application-list li {
    align-items: flex-start;
    flex-direction: column;
  }
  .application-detail {
    padding: 16px;
  }
}
</style>
