import { request } from './client'

/**
 * 对任务发起离线补采/恢复。
 * anomalyId 用于关联当前巡检发现；未传时后端会自动选取最近巡检中的 OPEN 异常。
 */
export function recoverTask(taskKey, { anomalyId, idempotencyKey } = {}) {
  return request(`/api/tasks/${encodeURIComponent(taskKey)}/recover`, {
    method: 'POST',
    params: { anomalyId },
    headers: idempotencyKey ? { 'Idempotency-Key': idempotencyKey } : {},
  })
}

/** 查询恢复动作详情，用于读取 beforeState/afterState 快照。 */
export function getRecoveryAction(actionId) {
  return request(`/api/recovery-actions/${encodeURIComponent(actionId)}`)
}
