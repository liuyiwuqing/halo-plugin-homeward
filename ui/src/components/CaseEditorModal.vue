<script setup lang="ts">
import { computed, onBeforeUnmount, reactive, ref, watch } from 'vue'
import { VButton, VModal } from '@halo-dev/components'
import { checkCaseDuplicates, reviewCaseWithAi } from '@/api'
import type { CaseAiReview, DuplicateCandidate, MissingPersonCaseVO } from '@/type'

const props = defineProps<{
  visible: boolean
  caseData?: MissingPersonCaseVO | null
  saving?: boolean
  error?: string
  reviewWarnings?: string[]
}>()

const emit = defineEmits<{
  close: []
  save: [value: MissingPersonCaseVO]
}>()

const title = computed(() => (props.caseData?.name ? '编辑寻亲案例' : '新增寻亲案例'))
const validationError = ref('')
const newGalleryUrl = ref('')
const galleryError = ref('')
const coverPreviewError = ref(false)
const displayedError = computed(() => props.error || validationError.value)
const slugLocked = computed(() =>
  Boolean(
    props.caseData?.publishedAt ||
    props.caseData?.foundAt ||
    props.caseData?.status === 'PUBLISHED' ||
    props.caseData?.status === 'FOUND',
  ),
)
const form = reactive<MissingPersonCaseVO>({
  slug: '',
  personName: '',
  title: '',
  gender: '',
  birthDate: '',
  missingDate: '',
  missingAge: undefined,
  currentAge: undefined,
  missingLocation: '',
  hometown: '',
  coverImage: '',
  gallery: [],
  physicalFeatures: '',
  description: '',
  contactName: '',
  contactPhone: '',
  sourceName: '',
  sourceUrl: '',
  status: 'DRAFT',
  priority: 0,
})

const duplicates = ref<DuplicateCandidate[]>([])
const duplicateLoading = ref(false)
const duplicateSearched = ref(false)
const duplicateError = ref('')
let duplicateSequence = 0
let duplicateKey = ''
let duplicateTimer: number | undefined
const aiReview = ref<CaseAiReview | null>(null)
const aiLoading = ref(false)
const aiError = ref('')
const aiMessage = ref('')

const checklist = computed(() => [
  { label: '姓名', ready: Boolean(form.personName?.trim()) },
  { label: '封面照片', ready: Boolean(form.coverImage?.trim()) },
  { label: '失踪时间', ready: Boolean(form.missingDate?.trim()) },
  { label: '失踪地点', ready: Boolean(form.missingLocation?.trim()) },
  { label: '详细描述', ready: Boolean(form.description?.trim()) },
  {
    label: '来源信息',
    ready: Boolean(form.sourceName?.trim() || form.sourceUrl?.trim()),
  },
])

function errorMessage(value: unknown, fallback: string) {
  const detail = (value as { response?: { data?: { detail?: string } } })?.response?.data?.detail
  return detail || (value instanceof Error ? value.message : fallback)
}

watch(
  () => [props.visible, props.caseData] as const,
  () => {
    validationError.value = ''
    newGalleryUrl.value = ''
    galleryError.value = ''
    coverPreviewError.value = false
    aiReview.value = null
    aiError.value = ''
    aiMessage.value = ''
    window.clearTimeout(duplicateTimer)
    duplicateTimer = undefined
    duplicateSequence++
    duplicateLoading.value = false
    duplicates.value = []
    duplicateSearched.value = false
    duplicateError.value = ''
    duplicateKey = ''
    Object.assign(form, {
      slug: '',
      personName: '',
      title: '',
      gender: '',
      birthDate: '',
      missingDate: '',
      missingAge: undefined,
      currentAge: undefined,
      missingLocation: '',
      hometown: '',
      coverImage: '',
      gallery: [],
      physicalFeatures: '',
      description: '',
      contactName: '',
      contactPhone: '',
      sourceName: '',
      sourceUrl: '',
      status: 'DRAFT',
      priority: 0,
      ...props.caseData,
    })
    if (props.visible && form.personName?.trim()) {
      void loadDuplicates()
    }
  },
  { immediate: true },
)

watch(
  () => form.coverImage,
  () => {
    coverPreviewError.value = false
  },
)

watch(
  () => [props.visible, form.personName] as const,
  () => {
    if (!props.visible) {
      window.clearTimeout(duplicateTimer)
      duplicateTimer = undefined
      return
    }
    scheduleDuplicateCheck()
  },
)

function scheduleDuplicateCheck() {
  window.clearTimeout(duplicateTimer)
  // 输入防抖期间先使旧请求失效，避免旧响应覆盖新输入。
  duplicateSequence++
  duplicateLoading.value = false
  duplicateTimer = window.setTimeout(() => {
    duplicateTimer = undefined
    void loadDuplicates()
  }, 350)
}

onBeforeUnmount(() => {
  window.clearTimeout(duplicateTimer)
  duplicateTimer = undefined
  duplicateSequence++
})

async function loadDuplicates(force = false) {
  if (!props.visible) return
  const personName = (form.personName || '').trim()
  if (!personName) {
    duplicateSequence++
    duplicates.value = []
    duplicateSearched.value = false
    duplicateError.value = ''
    duplicateKey = ''
    return
  }
  const payload = {
    name: props.caseData?.name,
    title: form.title || undefined,
    personName,
    gender: form.gender || undefined,
    birthDate: form.birthDate || undefined,
    missingDate: form.missingDate || undefined,
    missingAge: form.missingAge,
    currentAge: form.currentAge,
    missingLocation: form.missingLocation || undefined,
    hometown: form.hometown || undefined,
    sourceUrl: form.sourceUrl || undefined,
  }
  const key = JSON.stringify(payload)
  if (!force && key === duplicateKey) return
  duplicateKey = key
  const id = ++duplicateSequence
  duplicateLoading.value = true
  duplicateError.value = ''
  try {
    const result = await checkCaseDuplicates(payload)
    if (id !== duplicateSequence) return
    duplicates.value = Array.isArray(result) ? result : []
    duplicateSearched.value = true
  } catch {
    if (id !== duplicateSequence) return
    duplicates.value = []
    duplicateSearched.value = true
    duplicateError.value = '疑似重复检查暂时失败，可稍后重新检查。'
  } finally {
    if (id === duplicateSequence) duplicateLoading.value = false
  }
}

function isHttpUrl(value: string) {
  try {
    const url = new URL(value)
    return url.protocol === 'http:' || url.protocol === 'https:'
  } catch {
    return false
  }
}

function isImageUrl(value: string) {
  return isHttpUrl(value) || (value.startsWith('/') && !value.startsWith('//'))
}

function removeGalleryImage(index: number) {
  form.gallery = (form.gallery || []).filter((_, position) => position !== index)
  galleryError.value = ''
}

function addGalleryImage() {
  const url = newGalleryUrl.value.trim()
  if (!isImageUrl(url)) {
    galleryError.value = '照片地址必须是完整的 http(s) 地址或站内路径'
    return
  }
  if ((form.gallery || []).includes(url)) {
    galleryError.value = '这张照片已在相册中'
    return
  }
  if ((form.gallery || []).length >= 20) {
    galleryError.value = '相册最多保存 20 张照片'
    return
  }
  form.gallery = [...(form.gallery || []), url]
  newGalleryUrl.value = ''
  galleryError.value = ''
}

function submit() {
  if (!form.personName?.trim()) {
    validationError.value = '请填写失踪人员姓名'
    return
  }
  if (form.slug && !/^[a-z0-9]+(?:-[a-z0-9]+)*$/.test(form.slug.trim())) {
    validationError.value = 'Slug 只能包含小写字母、数字和连字符'
    return
  }
  if (form.contactPhone && !/^[+()\d][+()\d\s-]{5,23}$/.test(form.contactPhone.trim())) {
    validationError.value = '联系电话格式不正确，请填写数字、空格或连字符'
    return
  }
  if (form.sourceUrl && !isHttpUrl(form.sourceUrl.trim())) {
    validationError.value = '来源链接格式不正确，请填写以 http:// 或 https:// 开头的地址'
    return
  }
  if (form.gallery?.some((url) => !isImageUrl(url))) {
    validationError.value = '相册中有无效的照片地址，请移除后重试'
    return
  }
  validationError.value = ''
  emit('save', { ...form })
}

async function runAiReview() {
  if (aiLoading.value) return
  aiLoading.value = true
  aiError.value = ''
  aiMessage.value = ''
  try {
    aiReview.value = await reviewCaseWithAi({ ...form })
  } catch (value) {
    aiError.value = errorMessage(value, 'AI 质检失败，请检查 AI Foundation 配置')
  } finally {
    aiLoading.value = false
  }
}

function applyAiTitle() {
  if (aiReview.value?.suggestedTitle) {
    form.title = aiReview.value.suggestedTitle
    aiMessage.value = '已应用建议标题，保存前仍可继续修改。'
  }
}

function applyAiDescription() {
  if (aiReview.value?.suggestedDescription) {
    form.description = aiReview.value.suggestedDescription
    aiMessage.value = '已应用建议描述，保存前仍可继续修改。'
  }
}

async function copyAiShareText() {
  const text = aiReview.value?.shareText
  if (!text) return
  try {
    if (!navigator.clipboard?.writeText) throw new Error('Clipboard unavailable')
    await navigator.clipboard.writeText(text)
    aiMessage.value = '分享文案已复制。'
  } catch {
    aiMessage.value = '复制失败，请手动选择分享文案复制。'
  }
}
</script>

<template>
  <VModal
    class="homeward-case-modal"
    :visible="visible"
    :width="900"
    :title="title"
    :centered="false"
    :layer-closable="false"
    :body-class="['homeward-case-editor-body']"
    @close="emit('close')"
  >
    <section
      class="homeward-case-editor"
      role="dialog"
      aria-modal="true"
      aria-labelledby="homeward-case-editor-title"
    >
      <h2 id="homeward-case-editor-title" class="homeward-visually-hidden">{{ title }}</h2>
      <div class="homeward-editor-top">
        <p class="homeward-case-editor-intro">完善基本信息后保存，稍后仍可继续补充资料。</p>
        <div class="homeward-checklist" data-testid="publish-checklist">
          <span class="homeward-checklist-title">发布准备</span>
          <span
            v-for="item in checklist"
            :key="item.label"
            :class="['homeward-checklist-item', { 'is-ready': item.ready }]"
          >
            {{ item.label }}
          </span>
        </div>
      </div>
      <div
        v-if="reviewWarnings?.length"
        class="homeward-import-review-notice"
        data-testid="import-review-notice"
        role="status"
      >
        <strong>网页资料已回填，请先核对再保存</strong>
        <ul>
          <li v-for="warning in reviewWarnings" :key="warning">{{ warning }}</li>
        </ul>
      </div>

      <section class="homeward-duplicate-panel" data-testid="duplicate-panel" aria-live="polite">
        <div class="homeward-duplicate-head">
          <strong>疑似重复检查</strong>
          <button
            data-testid="duplicate-recheck"
            type="button"
            :disabled="duplicateLoading || !form.personName?.trim()"
            @click="loadDuplicates(true)"
          >
            重新检查
          </button>
        </div>
        <p v-if="duplicateLoading" class="homeward-duplicate-hint">正在检查相似案例…</p>
        <p v-else-if="duplicateError" class="homeward-duplicate-error">{{ duplicateError }}</p>
        <p v-else-if="duplicateSearched && !duplicates.length" class="homeward-duplicate-hint">
          未发现相似案例
        </p>
        <ul v-else-if="duplicates.length" class="homeward-duplicate-list">
          <li v-for="candidate in duplicates" :key="candidate.name || candidate.title">
            <div>
              <strong>{{ candidate.title || candidate.personName || candidate.name }}</strong>
              <small>
                {{ candidate.personName || '姓名待确认' }} · {{ candidate.status || '未知状态' }} ·
                相似度 {{ candidate.score }}
              </small>
              <p>{{ (candidate.reasons || []).join('、') }}</p>
            </div>
          </li>
        </ul>
        <p v-else class="homeward-duplicate-hint">填写姓名后自动检查疑似重复案例。</p>
      </section>

      <section class="homeward-ai-panel" data-testid="ai-review-panel">
        <div class="homeward-ai-head">
          <div>
            <strong>AI 质检与润色</strong>
            <p>确定性检查完整度与隐私风险，AI 建议仅供参考，不会自动保存。</p>
          </div>
          <VButton
            data-testid="ai-review-case"
            color="neutral"
            variant="solid"
            size="sm"
            v-permission="['plugin:homeward:console:manage']"
            :disabled="aiLoading || saving"
            :loading="aiLoading"
            @click="runAiReview"
          >
            {{ aiLoading ? '分析中…' : 'AI 质检与润色' }}
          </VButton>
        </div>
        <p v-if="aiError" class="homeward-form-error" role="alert">{{ aiError }}</p>
        <template v-if="aiReview">
          <div class="homeward-ai-score">
            <strong>质量分 {{ aiReview.qualityScore }}</strong>
            <span class="homeward-ai-score-track" aria-hidden="true">
              <span :style="{ width: `${aiReview.qualityScore}%` }"></span>
            </span>
            <small v-if="aiReview.modelName">模型：{{ aiReview.modelName }}</small>
          </div>
          <div v-if="aiReview.missingFields?.length" class="homeward-ai-chips">
            <span v-for="field in aiReview.missingFields" :key="field">{{ field }}</span>
          </div>
          <div v-if="aiReview.riskWarnings?.length" class="homeward-ai-list is-risk">
            <strong>需要核对</strong>
            <ul>
              <li v-for="warning in aiReview.riskWarnings" :key="warning">{{ warning }}</li>
            </ul>
          </div>
          <div v-if="aiReview.tips?.length" class="homeward-ai-list">
            <strong>改进建议</strong>
            <ul>
              <li v-for="tip in aiReview.tips" :key="tip">{{ tip }}</li>
            </ul>
          </div>
          <p v-if="aiReview.summary" class="homeward-ai-summary">{{ aiReview.summary }}</p>
          <div v-if="aiReview.suggestedTitle" class="homeward-ai-suggestion">
            <div>
              <small>建议标题</small>
              <p>{{ aiReview.suggestedTitle }}</p>
            </div>
            <button data-testid="apply-ai-title" type="button" @click="applyAiTitle">
              应用标题
            </button>
          </div>
          <div v-if="aiReview.suggestedDescription" class="homeward-ai-suggestion">
            <div>
              <small>建议描述</small>
              <p>{{ aiReview.suggestedDescription }}</p>
            </div>
            <button data-testid="apply-ai-description" type="button" @click="applyAiDescription">
              应用描述
            </button>
          </div>
          <div v-if="aiReview.shareText" class="homeward-ai-suggestion">
            <div>
              <small>公益转发文案</small>
              <p>{{ aiReview.shareText }}</p>
            </div>
            <button data-testid="copy-ai-share" type="button" @click="copyAiShareText">
              复制分享文案
            </button>
          </div>
          <p v-if="aiMessage" class="homeward-ai-message" role="status">{{ aiMessage }}</p>
        </template>
      </section>

      <form class="homeward-case-editor-form" @submit.prevent="submit">
        <fieldset class="homeward-form-section">
          <legend>基本信息</legend>
          <p>用于确认失踪人员身份和失踪时间地点。</p>
          <div class="homeward-form-grid">
            <FormKit
              v-model="form.personName"
              outer-class="homeward-form-field"
              type="text"
              name="personName"
              label="姓名"
              validation="required"
            />
            <FormKit
              v-model="form.title"
              outer-class="homeward-form-field"
              type="text"
              name="title"
              label="案例标题"
            />
            <FormKit
              v-model="form.gender"
              outer-class="homeward-form-field"
              type="select"
              name="gender"
              label="性别"
              :options="[
                { label: '未填写', value: '' },
                { label: '男', value: '男' },
                { label: '女', value: '女' },
                { label: '其他', value: '其他' },
              ]"
            />
            <FormKit
              v-model="form.birthDate"
              outer-class="homeward-form-field"
              type="date"
              name="birthDate"
              label="出生日期"
            />
            <FormKit
              v-model="form.missingDate"
              outer-class="homeward-form-field"
              type="date"
              name="missingDate"
              label="失踪日期"
            />
            <FormKit
              v-model.number="form.missingAge"
              outer-class="homeward-form-field"
              type="number"
              name="missingAge"
              label="失踪时年龄"
              min="0"
            />
            <FormKit
              v-model.number="form.currentAge"
              outer-class="homeward-form-field"
              type="number"
              name="currentAge"
              label="当前年龄"
              min="0"
            />
            <FormKit
              v-model="form.hometown"
              outer-class="homeward-form-field"
              type="text"
              name="hometown"
              label="籍贯"
            />
            <FormKit
              v-model="form.missingLocation"
              outer-class="homeward-form-field is-wide"
              type="text"
              name="missingLocation"
              label="失踪地点"
            />
            <FormKit
              v-model="form.slug"
              outer-class="homeward-form-field"
              type="text"
              name="slug"
              label="Slug"
              :disabled="slugLocked"
              :help="
                slugLocked
                  ? '已公开或结案的案例保留原链接，不能修改访问标识'
                  : '留空时由系统自动生成'
              "
            />
            <FormKit
              v-model="form.status"
              outer-class="homeward-form-field"
              type="select"
              name="status"
              label="状态"
              :options="[
                { label: '草稿', value: 'DRAFT' },
                { label: '已发布', value: 'PUBLISHED' },
                { label: '已找到', value: 'FOUND' },
                { label: '已归档', value: 'ARCHIVED' },
              ]"
            />
            <FormKit
              v-model.number="form.priority"
              outer-class="homeward-form-field"
              type="number"
              name="priority"
              label="展示优先级"
              help="数字越大，公开页面中的展示顺序越靠前"
              min="0"
            />
          </div>
        </fieldset>

        <fieldset class="homeward-form-section">
          <legend>照片与相册</legend>
          <p>建议使用清晰的公开照片；导入只保存照片地址，不会下载为附件。</p>
          <div class="homeward-cover-preview">
            <img
              v-if="form.coverImage && !coverPreviewError"
              :src="form.coverImage"
              alt="封面预览"
              loading="lazy"
              @error="coverPreviewError = true"
            />
            <span v-else-if="form.coverImage">封面预览加载失败</span>
            <span v-else>暂无封面照片</span>
          </div>
          <FormKit
            v-model="form.coverImage"
            outer-class="homeward-form-field homeward-cover-field"
            type="attachment"
            name="coverImage"
            label="封面图"
            help="建议使用横向或接近 4:3 的图片"
            :accepts="['image/*']"
            width="100%"
          />
          <div class="homeward-gallery-editor" data-testid="gallery-editor">
            <div class="homeward-gallery-heading">
              <span>相册照片</span>
              <span class="homeward-gallery-count">{{ form.gallery?.length || 0 }} 张</span>
            </div>
            <div v-if="form.gallery?.length" class="homeward-gallery-list">
              <div
                v-for="(url, index) in form.gallery"
                :key="`${url}-${index}`"
                class="homeward-gallery-item"
              >
                <img :src="url" :alt="`相册照片 ${index + 1}`" loading="lazy" />
                <button
                  type="button"
                  class="homeward-gallery-remove"
                  :aria-label="`移除第 ${index + 1} 张照片`"
                  @click="removeGalleryImage(index)"
                >
                  ×
                </button>
              </div>
            </div>
            <p v-else class="homeward-gallery-empty">导入网页或手动添加照片后，会显示在这里。</p>
            <div class="homeward-gallery-add">
              <input
                v-model="newGalleryUrl"
                type="url"
                placeholder="粘贴照片地址"
                aria-label="添加照片地址"
                @keydown.enter.prevent="addGalleryImage"
              />
              <VButton color="neutral" variant="solid" size="sm" @click="addGalleryImage">
                添加照片
              </VButton>
            </div>
            <p v-if="galleryError" class="homeward-gallery-error" role="alert">
              {{ galleryError }}
            </p>
          </div>
        </fieldset>

        <fieldset class="homeward-form-section">
          <legend>详情与特征</legend>
          <p>这些信息会用于公益页面展示，请尽量准确、克制地描述。</p>
          <div class="homeward-display-copy">
            <FormKit
              v-model="form.physicalFeatures"
              outer-class="homeward-form-field homeward-textarea-field"
              type="textarea"
              name="physicalFeatures"
              label="体貌特征"
              :auto-height="true"
            />
            <FormKit
              v-model="form.description"
              outer-class="homeward-form-field homeward-textarea-field"
              type="textarea"
              name="description"
              label="详细描述"
              :auto-height="true"
            />
          </div>
        </fieldset>

        <fieldset class="homeward-form-section">
          <legend>来源与联系方式</legend>
          <p>联系方式仅供寻亲核实使用，发布前请确认获得授权。</p>
          <div class="homeward-form-grid">
            <FormKit
              v-model="form.contactName"
              outer-class="homeward-form-field"
              type="text"
              name="contactName"
              label="联系人"
            />
            <FormKit
              v-model="form.contactPhone"
              outer-class="homeward-form-field"
              type="text"
              name="contactPhone"
              label="联系电话"
            />
            <FormKit
              v-model="form.sourceName"
              outer-class="homeward-form-field"
              type="text"
              name="sourceName"
              label="来源名称"
            />
            <FormKit
              v-model="form.sourceUrl"
              outer-class="homeward-form-field"
              type="url"
              name="sourceUrl"
              label="来源链接"
            />
          </div>
        </fieldset>
      </form>
      <p v-if="displayedError" class="homeward-form-error" role="alert">{{ displayedError }}</p>
    </section>
    <template #footer>
      <VButton color="neutral" variant="solid" @click="emit('close')">取消</VButton>
      <VButton
        data-testid="save-case"
        color="primary"
        :disabled="saving"
        :loading="saving"
        @click="submit"
      >
        {{ saving ? '保存中' : '保存案例' }}
      </VButton>
    </template>
  </VModal>
</template>
