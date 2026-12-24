import { request } from './client'

/**
 * 触发原始回答重新解析。
 * 同一用户动作应带同一个 Idempotency-Key；后端会按 key 或同 capture 活跃 job 复用已有任务。
 */
export function reanalyzeCapture(captureId, idempotencyKey) {
  return request(`/api/captures/${encodeURIComponent(captureId)}/reanalyze`, {
    method: 'POST',
    headers: idempotencyKey ? { 'Idempotency-Key': idempotencyKey } : {},
  })
}

/** 轮询异步任务状态（QUEUED/RUNNING/SUCCEEDED/FAILED）。 */
export function getJob(jobId) {
  return request(`/api/jobs/${encodeURIComponent(jobId)}`)
}
