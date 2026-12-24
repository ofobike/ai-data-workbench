import { onBeforeUnmount, ref } from 'vue'
import { waitForJob } from '@/services/jobPoller'

/**
 * 管理单个页面的当前异步任务：开始轮询、更新状态、取消旧轮询、卸载清理。
 */
export function useAsyncJob() {
  const activeJob = ref(null)
  let disposed = false
  let pollToken = 0

  function cancel() {
    pollToken += 1
    activeJob.value = null
  }

  async function wait(jobId, { initialJob } = {}) {
    if (!jobId) return null
    const token = ++pollToken
    activeJob.value = initialJob || { jobId, status: 'QUEUED' }
    try {
      const job = await waitForJob(jobId, {
        onUpdate: (latest) => {
          if (token === pollToken && !disposed) {
            activeJob.value = latest
          }
        },
        cancelled: () => token !== pollToken || disposed,
      })
      if (token !== pollToken || disposed) return null
      return job
    } catch (err) {
      // 页面切换或刷新导致取消时，不向页面暴露“轮询已取消”错误
      if (token !== pollToken || disposed) return null
      throw err
    }
  }

  function isDisposed() {
    return disposed
  }

  onBeforeUnmount(() => {
    disposed = true
    pollToken += 1
  })

  return { activeJob, wait, cancel, isDisposed }
}
