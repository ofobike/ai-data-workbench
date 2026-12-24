<script setup>
import { computed, inject, onBeforeUnmount, ref, watch } from 'vue'
import { RouterLink, useRoute } from 'vue-router'
import { getTaskDetail } from '@/api/tasks'
import { reanalyzeCapture as reanalyzeCaptureApi } from '@/api/analysis'
import { recoverTask as recoverTaskApi } from '@/api/recovery'
import AsyncJobNotice from '@/components/common/AsyncJobNotice.vue'
import TaskInfoCard from '@/components/tasks/TaskInfoCard.vue'
import ValidityCard from '@/components/tasks/ValidityCard.vue'
import CaptureList from '@/components/tasks/CaptureList.vue'
import AnalysisResultList from '@/components/tasks/AnalysisResultList.vue'
import AttemptHistoryTable from '@/components/tasks/AttemptHistoryTable.vue'
import RecoveryPanel from '@/components/tasks/RecoveryPanel.vue'
import JobHistoryTable from '@/components/tasks/JobHistoryTable.vue'
import { useAsyncJob } from '@/composables/useAsyncJob'
import { newIdempotencyKey } from '@/utils/idempotency'

const route = useRoute()
const refreshVersion = inject('refreshVersion', ref(0))
// 异步任务状态与轮询生命周期统一交给 composable：路由切换/刷新时取消旧轮询。
const { activeJob, wait: waitForTrackedJob, cancel: cancelJob, isDisposed } = useAsyncJob()

const detail = ref(null)
const loading = ref(false)
const error = ref('')
const notice = ref('')
const busyAction = ref('')

// taskKey 是详情页主键（含 "|"），因此放在 query；anomalyId 仅用于恢复时关联巡检异常。
const taskKey = computed(() => (typeof route.query.taskKey === 'string' ? route.query.taskKey : ''))
const incomingAnomalyId = computed(() =>
  typeof route.query.anomalyId === 'string' ? route.query.anomalyId : '',
)

let disposed = false

// 没有 taskKey 属于无效入口，直接给页面提示而不发请求；
// 请求结束前检查 disposed，避免离开页面后仍更新 detail/loading/error。
async function loadDetail() {
  if (!taskKey.value) {
    detail.value = null
    error.value = '缺少 taskKey，请从任务列表进入详情。'
    return
  }
  loading.value = true
  error.value = ''
  try {
    const data = await getTaskDetail(taskKey.value)
    if (!disposed) detail.value = data
  } catch (err) {
    if (!disposed) {
      error.value = err.message
      detail.value = null
    }
  } finally {
    if (!disposed) loading.value = false
  }
}

// 统一等待异步任务到达终态：
// - waitForTrackedJob 在路由切换/卸载时会返回 null，此时不再刷新详情；
// - FAILED 只更新错误提示，但仍刷新详情，让 job 历史和 attempt 失败状态可见。
async function trackJob(jobId, initialJob, { onDone = '异步任务完成', onFailed = '异步任务' } = {}) {
  const job = await waitForTrackedJob(jobId, { initialJob })
  if (!job) return null
  if (job.status === 'FAILED') {
    notice.value = `${onFailed}失败：${job.errorMessage || '未知错误'}`
  } else {
    notice.value = onDone
  }
  await loadDetail()
  return job
}

// 每个用户动作单独生成幂等键；busyAction 锁定并发的解析/恢复动作。
// actionKey 用于 finally 中只清理本次动作，防止旧请求结束误清掉后续动作的 busy 状态。
async function reanalyzeCapture(capture) {
  if (busyAction.value) return
  const actionKey = `reanalyze-${capture.captureId}`
  busyAction.value = actionKey
  error.value = ''
  notice.value = ''
  try {
    const response = await reanalyzeCaptureApi(capture.captureId, newIdempotencyKey('reparse'))
    notice.value = response.reused
      ? `同一 capture 已有活跃解析任务，复用 job：${response.job.jobId}`
      : `重新解析已提交，job：${response.job.jobId}`
    if (response.job?.jobId) {
      await trackJob(response.job.jobId, response.job, {
        onDone: '重新解析完成，结果已刷新',
        onFailed: '重新解析',
      })
    }
  } catch (err) {
    if (!disposed && !isDisposed()) error.value = err.message
  } finally {
    if (!disposed && busyAction.value === actionKey) busyAction.value = ''
  }
}

// 补采恢复：把当前 route 的 anomalyId 传给后端；后端返回已有恢复动作时 reused=true，
// 仍然等待/展示对应 job，保证重复点击不会创建新的 attempt。
async function recoverTask() {
  if (busyAction.value) return
  const actionKey = 'recover'
  busyAction.value = actionKey
  error.value = ''
  notice.value = ''
  try {
    const response = await recoverTaskApi(taskKey.value, {
      anomalyId: incomingAnomalyId.value || undefined,
      idempotencyKey: newIdempotencyKey('recover'),
    })
    notice.value = response.reused
      ? `任务已有恢复记录，复用 action：${response.actionId}，job：${response.jobId}`
      : `补采恢复已提交，action：${response.actionId}，job：${response.jobId}`
    const initialJob = {
      jobId: response.jobId,
      jobType: 'RECOVERY',
      status: response.status,
      mode: response.mode,
    }
    if (response.jobId) {
      await trackJob(response.jobId, initialJob, {
        onDone: '补采恢复完成，结果已刷新',
        onFailed: '补采恢复',
      })
    } else {
      activeJob.value = initialJob
      await loadDetail()
    }
  } catch (err) {
    if (!disposed && !isDisposed()) error.value = err.message
  } finally {
    if (!disposed && busyAction.value === actionKey) busyAction.value = ''
  }
}

// 路由切换 taskKey 时清理上一任务的轮询和提示状态；immediate 保证进入详情页立即加载。
watch(
  () => route.query.taskKey,
  () => {
    cancelJob()
    busyAction.value = ''
    notice.value = ''
    error.value = ''
    loadDetail()
  },
  { immediate: true },
)

// seed 导入后刷新当前任务；取消可能在途的旧异步轮询，避免旧 job 状态回写。
watch(refreshVersion, () => {
  cancelJob()
  busyAction.value = ''
  loadDetail()
})

onBeforeUnmount(() => {
  disposed = true
  cancelJob()
})
</script>

<template>
  <section class="card">
    <div class="row-gap" style="justify-content: space-between;">
      <div>
        <h2 style="margin: 0; font-size: 18px;">任务详情</h2>
        <div class="muted">{{ taskKey || '未指定 taskKey' }}</div>
      </div>
      <div class="row-gap">
        <button :disabled="loading" @click="loadDetail">刷新</button>
        <RouterLink to="/tasks">返回任务列表</RouterLink>
      </div>
    </div>
  </section>

  <div v-if="notice" class="notice">{{ notice }}</div>
  <AsyncJobNotice :job="activeJob" title="当前异步任务" />
  <div v-if="error" class="card error-card">{{ error }}</div>
  <div v-if="loading && !detail" class="card muted">加载中...</div>

  <template v-if="detail">
    <TaskInfoCard :detail="detail" />
    <ValidityCard :validity="detail.validity" />
    <CaptureList
      :captures="detail.captures || []"
      :busy-action="busyAction"
      @reanalyze="reanalyzeCapture"
    />
    <AnalysisResultList :results="detail.analysisResults || []" />

    <div class="grid-2">
      <AttemptHistoryTable :attempts="detail.attempts || []" />
      <RecoveryPanel
        :incoming-anomaly-id="incomingAnomalyId"
        :recovery-fixture="detail.recoveryFixture"
        :recovery-actions="detail.recoveryActions || []"
        :busy-action="busyAction"
        @recover="recoverTask"
      />
    </div>

    <JobHistoryTable :jobs="detail.jobs || []" />
  </template>
</template>
