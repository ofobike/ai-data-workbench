export const ANOMALY_LABELS = {
  missing_task: '缺失任务',
  collection_failed: '采集失败',
  analysis_failed: '分析失败',
  running_stale: '运行中超时',
  queued_stale: '排队超时',
  completed_without_result: '完成但无结果',
  duplicate_attempt: '重复执行',
  invalid_evidence: '无效证据',
  unsupported_citation: '不支持引用',
  aggregate_inconsistency: '聚合快照不一致',
}

export const ANOMALY_OPTIONS = Object.entries(ANOMALY_LABELS).map(([value, label]) => ({ value, label }))

export const LATEST_STATE_OPTIONS = [
  { value: 'missing', label: '未执行' },
  { value: 'queued', label: '排队中' },
  { value: 'running', label: '运行中' },
  { value: 'completed', label: '已完成' },
  { value: 'collection_failed', label: '采集失败' },
  { value: 'analysis_failed', label: '分析失败' },
]

export const ATTEMPT_STATE_LABELS = {
  missing: '未执行',
  queued: '排队中',
  running: '运行中',
  completed: '已完成',
  collection_failed: '采集失败',
  analysis_failed: '分析失败',
}

export const JOB_STATUS_LABELS = {
  QUEUED: '排队中',
  RUNNING: '运行中',
  SUCCEEDED: '成功',
  FAILED: '失败',
}

export const ANOMALY_STATUS_LABELS = {
  OPEN: '未解决',
  RESOLVED: '已解决',
  SUPERSEDED: '已被新版本取代',
}

export function anomalyLabel(code) {
  if (!code) return '—'
  return ANOMALY_LABELS[code] || code
}

export function attemptStateLabel(state) {
  if (!state) return '未执行'
  return ATTEMPT_STATE_LABELS[state] || state
}

export function jobStatusLabel(status) {
  if (!status) return '—'
  return JOB_STATUS_LABELS[status] || status
}

export function anomalyStatusLabel(status) {
  if (!status) return '—'
  return ANOMALY_STATUS_LABELS[status] || status
}

export function formatRate(value) {
  if (value === null || value === undefined) return '—'
  const num = Number(value)
  if (Number.isNaN(num)) return '—'
  return `${(num * 100).toFixed(1)}%`
}

export function formatRateLong(value) {
  if (value === null || value === undefined) return '—'
  const num = Number(value)
  if (Number.isNaN(num)) return '—'
  return `${(num * 100).toFixed(2)}%`
}

export function formatJson(value) {
  if (value === null || value === undefined) return '—'
  return JSON.stringify(value, null, 2)
}

export function compactDetails(details) {
  if (!details || typeof details !== 'object') return '—'
  return Object.entries(details)
    .map(([key, value]) => `${key}: ${typeof value === 'object' ? JSON.stringify(value) : value}`)
    .join('；')
}

export function newIdempotencyKey(prefix) {
  const uuid = globalThis.crypto?.randomUUID?.() || `${Date.now()}-${Math.random().toString(16).slice(2)}`
  return `${prefix}-${uuid}`
}
