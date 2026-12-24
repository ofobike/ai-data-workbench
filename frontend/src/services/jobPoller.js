import { getJob } from '@/api/analysis'

/**
 * 轮询后端异步 job，直到 SUCCEEDED / FAILED 或调用方取消。
 * - 只把终态视为结束，页面才能展示中间 QUEUED/RUNNING 状态；
 * - cancelled 回调由调用方控制，用于路由切换或刷新时停止旧轮询；
 * - maxAttempts 防止后端卡住时页面无限请求。
 */
export async function waitForJob(jobId, { onUpdate, cancelled, intervalMs = 800, maxAttempts = 150 } = {}) {
  for (let attempt = 0; attempt < maxAttempts; attempt += 1) {
    if (cancelled?.()) {
      throw new Error('任务轮询已取消')
    }
    const job = await getJob(jobId)
    onUpdate?.(job)
    // 只有终态才结束轮询；其他状态继续等待，避免页面过早刷新拿到旧结果。
    if (job.status === 'SUCCEEDED' || job.status === 'FAILED') {
      return job
    }
    await new Promise((resolve) => setTimeout(resolve, intervalMs))
  }
  throw new Error('异步任务超时，请稍后刷新查看')
}
