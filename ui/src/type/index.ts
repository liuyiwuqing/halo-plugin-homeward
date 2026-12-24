export type CaseStatus = 'DRAFT' | 'PUBLISHED' | 'FOUND' | 'ARCHIVED'

export type ClueStatus = 'PENDING' | 'CONTACTED' | 'INVALID' | 'RESOLVED'

export interface ClueProcessingRecord {
  previousStatus?: ClueStatus
  status?: ClueStatus
  handler?: string
  processNote?: string
  processedAt?: string
  legacy?: boolean
}

export interface MissingPersonCaseVO {
  name?: string
  slug?: string
  title?: string
  personName?: string
  gender?: string
  birthDate?: string
  missingDate?: string
  missingAge?: number
  currentAge?: number
  missingLocation?: string
  hometown?: string
  coverImage?: string
  gallery?: string[]
  physicalFeatures?: string
  description?: string
  contactName?: string
  contactPhone?: string
  sourceName?: string
  sourceUrl?: string
  status?: CaseStatus
  priority?: number
  publishedAt?: string
  foundAt?: string
}

export interface ClueReportVO {
  name?: string
  caseSlug?: string
  caseTitle?: string
  submitterName?: string
  submitterRole?: string
  contact?: string
  content?: string
  location?: string
  ipHash?: string
  userAgent?: string
  status?: ClueStatus
  handler?: string
  processNote?: string
  submittedAt?: string
  updatedAt?: string
  processingHistory?: ClueProcessingRecord[]
  aiSummary?: string
  aiTags?: string[]
  aiPriority?: 'HIGH' | 'MEDIUM' | 'LOW'
  aiSuggestedReply?: string
  aiSuggestedProcessNote?: string
  aiAnalyzedAt?: string
  aiModelName?: string
}

export interface ListResult<T> {
  page: number
  size: number
  total: number
  items: T[]
}

export interface DashboardStats {
  totalCases: number
  publishedCases: number
  foundCases: number
  pendingClues: number
  pendingApplications: number
  draftCases: number
}

export interface AutoImportRunSummary {
  trigger?: string
  startedAt?: string
  finishedAt?: string
  imported: number
  markedFound: number
  failed: number
  errors?: string[]
}

export interface AutoImportStatus {
  enabled: boolean
  intervalMinutes: number
  maxPerRun: number
  autoPublish: boolean
  running: boolean
  lastRun?: AutoImportRunSummary | null
  nextRunAt?: string | null
}

export interface MissingPersonCasePayload {
  metadata?: {
    name?: string
  }
  spec: Partial<MissingPersonCaseVO>
}

export interface CaseImportRequest {
  sourceUrl?: string
  pageContent?: string
  ai?: boolean
  modelName?: string
}

export interface CaseImportPreview {
  caseData: MissingPersonCaseVO
  extractedFieldCount: number
  warnings: string[]
  aiGenerated?: boolean
  aiAvailable?: boolean
  aiRecommended?: boolean
  parser?: string
  modelName?: string
}

export interface CaseImportBatchRequest {
  items: CaseImportRequest[]
  modelName?: string
}

export interface CaseImportBatchItem {
  index: number
  sourceUrl?: string
  preview?: CaseImportPreview
  error?: string
}

export interface CaseImportBatchPreview {
  items: CaseImportBatchItem[]
  succeeded: number
  failed: number
}

export interface DuplicateCandidate {
  name?: string
  slug?: string
  title?: string
  personName?: string
  status?: string
  score: number
  reasons: string[]
}

export interface DuplicateCheckRequest {
  name?: string
  title?: string
  personName?: string
  gender?: string
  birthDate?: string
  missingDate?: string
  missingAge?: number
  currentAge?: number
  missingLocation?: string
  hometown?: string
  sourceUrl?: string
}

export interface BatchCaseStatusResult {
  updated: number
  failed: Array<{ name: string; message: string }>
}

export interface CaseAiReview {
  qualityScore: number
  missingFields: string[]
  tips: string[]
  riskWarnings: string[]
  summary?: string
  suggestedTitle?: string
  suggestedDescription?: string
  shareText?: string
  modelName?: string
  generatedAt?: string
  aiGenerated: boolean
}

export interface ClueAiInsight {
  clueName?: string
  summary?: string
  tags?: string[]
  priority?: 'HIGH' | 'MEDIUM' | 'LOW'
  suggestedReply?: string
  suggestedProcessNote?: string
  modelName?: string
  analyzedAt?: string
}

export interface ApplicationAiReview {
  applicationName?: string
  summary?: string
  tags?: string[]
  riskWarnings?: string[]
  duplicateHints?: string[]
  suggestedNote?: string
  suggestedReply?: string
  modelName?: string
  analyzedAt?: string
}

export interface AiOverviewBrief {
  brief: string
  modelName?: string
  generatedAt?: string
}
