import { request } from './client'

export function recoverTask(taskKey, { anomalyId, idempotencyKey } = {}) {
  return request(`/api/tasks/${encodeURIComponent(taskKey)}/recover`, {
    method: 'POST',
    params: { anomalyId },
    headers: idempotencyKey ? { 'Idempotency-Key': idempotencyKey } : {},
  })
}

export function getRecoveryAction(actionId) {
  return request(`/api/recovery-actions/${encodeURIComponent(actionId)}`)
}
