import { getJob } from '@/api/analysis'

/**
 * 轮询后端异步 job，直到 SUCCEEDED / FAILED 或调用方取消。
 * onUpdate 用于把最新 job 状态同步到页面。
 */
export async function waitForJob(jobId, { onUpdate, cancelled, intervalMs = 800, maxAttempts = 150 } = {}) {
  for (let attempt = 0; attempt < maxAttempts; attempt += 1) {
    if (cancelled?.()) {
      throw new Error('任务轮询已取消')
    }
    const job = await getJob(jobId)
    onUpdate?.(job)
    if (job.status === 'SUCCEEDED' || job.status === 'FAILED') {
      return job
    }
    await new Promise((resolve) => setTimeout(resolve, intervalMs))
  }
  throw new Error('异步任务超时，请稍后刷新查看')
}
