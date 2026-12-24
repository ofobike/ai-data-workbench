import { request } from './client'

export function reanalyzeCapture(captureId, idempotencyKey) {
  return request(`/api/captures/${encodeURIComponent(captureId)}/reanalyze`, {
    method: 'POST',
    headers: idempotencyKey ? { 'Idempotency-Key': idempotencyKey } : {},
  })
}

export function getJob(jobId) {
  return request(`/api/jobs/${encodeURIComponent(jobId)}`)
}
