import { onBeforeUnmount, ref } from 'vue'
import { waitForJob } from '@/services/jobPoller'

/**
 * 管理单个页面的当前异步任务：开始轮询、更新状态、取消旧轮询、卸载清理。
 * pollToken 解决快速切换任务/路由时旧轮询回写覆盖新状态的问题；
 * disposed 防止组件卸载后继续修改 ref。
 */
export function useAsyncJob() {
  const activeJob = ref(null)
  let disposed = false
  let pollToken = 0

  function cancel() {
    // 递增 token 使旧 waitForJob 的 onUpdate/cancelled 立即失效。
    pollToken += 1
    activeJob.value = null
  }

  async function wait(jobId, { initialJob } = {}) {
    if (!jobId) return null
    const token = ++pollToken
    // 先展示提交时返回的初始状态，再交给轮询更新，避免页面短暂空白。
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
      // 页面切换或刷新导致取消时，不向页面暴露“轮询已取消”错误；
      // 只有当前 token 对应的真实请求失败才向上抛出。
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
