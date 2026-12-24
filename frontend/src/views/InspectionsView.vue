<script setup>
import { computed, inject, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { getLatestInspection, runInspection as runInspectionApi } from '@/api/inspections'
import { recoverTask as recoverTaskApi } from '@/api/recovery'
import AsyncJobNotice from '@/components/common/AsyncJobNotice.vue'
import InspectionControls from '@/components/inspections/InspectionControls.vue'
import InspectionSummary from '@/components/inspections/InspectionSummary.vue'
import AnomalyFilterBar from '@/components/inspections/AnomalyFilterBar.vue'
import AnomalyTable from '@/components/inspections/AnomalyTable.vue'
import { useAsyncJob } from '@/composables/useAsyncJob'
import { anomalyLabel } from '@/constants/labels'
import { newIdempotencyKey } from '@/utils/idempotency'

const refreshVersion = inject('refreshVersion', ref(0))
// 恢复动作的 job 轮询也用统一的 composable 管理，页面卸载/刷新时自动取消。
const { activeJob, wait: waitForTrackedJob, cancel: cancelJob, isDisposed } = useAsyncJob()

const run = ref(null)
const loading = ref(false)
const running = ref(false)
const error = ref('')
const info = ref('')
const notice = ref('')
const asOf = ref('')
const filterStatus = ref('OPEN')
const filterType = ref('')
const keyword = ref('')
const busyAction = ref('')

let disposed = false

const anomalies = computed(() => run.value?.anomalies || [])

// statusCounts 统计整次巡检的全部异常（用于和 run.anomalyCount 对照）；
// filteredAnomalies 才是当前本地筛选条件命中的子集。
const statusCounts = computed(() => {
  const counts = { OPEN: 0, RESOLVED: 0, SUPERSEDED: 0 }
  for (const item of anomalies.value) {
    if (counts[item.status] !== undefined) counts[item.status] += 1
  }
  return counts
})

// 状态/类型/关键字过滤全部在前端执行，不重新运行巡检；
// 关键字同时检索 anomalyId、taskKey、类型和 details JSON，便于定位聚合异常。
const filteredAnomalies = computed(() => {
  const needle = keyword.value.trim().toLowerCase()
  return anomalies.value.filter((item) => {
    if (filterStatus.value !== 'ALL' && item.status !== filterStatus.value) return false
    if (filterType.value && item.anomalyType !== filterType.value) return false
    if (!needle) return true
    const haystack = [
      item.anomalyId,
      item.taskKey,
      item.anomalyType,
      anomalyLabel(item.anomalyType),
      JSON.stringify(item.details || {}),
    ]
      .filter(Boolean)
      .join(' ')
      .toLowerCase()
    return haystack.includes(needle)
  })
})

async function loadLatest() {
  loading.value = true
  error.value = ''
  try {
    const data = await getLatestInspection()
    if (!disposed) {
      run.value = data
      info.value = ''
    }
  } catch (err) {
    if (disposed) return
    // 404 表示数据库尚无巡检批次，属于正常的“未运行”空状态，不当作错误提示。
    if (err.status === 404) {
      run.value = null
      info.value = err.message || '尚未执行过巡检'
      error.value = ''
    } else {
      error.value = err.message
    }
  } finally {
    if (!disposed) loading.value = false
  }
}

// 巡检接口是同步返回 run + anomalies；成功后直接用返回结果替换页面数据。
// running 状态防止重复点击产生多个巡检批次。
async function runInspection() {
  if (running.value) return
  running.value = true
  error.value = ''
  notice.value = ''
  try {
    const data = await runInspectionApi(asOf.value.trim() || undefined)
    if (!disposed) {
      run.value = data
      info.value = ''
      notice.value = `巡检完成：runId=${data.runId}，发现 ${data.anomalyCount} 条`
    }
  } catch (err) {
    if (!disposed) error.value = err.message
  } finally {
    if (!disposed) running.value = false
  }
}

// 巡检表格的恢复：只处理有 taskKey 的任务级异常，并把 anomalyId 传给后端。
// 等待 job 终态后重新拉取最新巡检，异常 RESOLVED 状态才会出现在页面上。
async function recoverAnomaly(anomaly) {
  if (busyAction.value || !anomaly.taskKey) return
  const actionKey = anomaly.anomalyId
  busyAction.value = actionKey
  error.value = ''
  notice.value = ''
  try {
    const response = await recoverTaskApi(anomaly.taskKey, {
      anomalyId: anomaly.anomalyId,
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
      const job = await waitForTrackedJob(response.jobId, { initialJob })
      if (!job) return
      if (job.status === 'FAILED') {
        notice.value = `补采恢复失败：${job.errorMessage || '未知错误'}`
      } else {
        notice.value = `补采恢复完成，actionId=${response.actionId}`
      }
      await loadLatest()
      if (!isDisposed() && job.status !== 'FAILED') {
        notice.value = `补采恢复完成，actionId=${response.actionId}；巡检异常已刷新，重新运行巡检查看最新汇总`
      }
    } else {
      activeJob.value = initialJob
      await loadLatest()
    }
  } catch (err) {
    if (!disposed && !isDisposed()) error.value = err.message
  } finally {
    if (!disposed && busyAction.value === actionKey) busyAction.value = ''
  }
}

onMounted(loadLatest)

// seed 导入会清空巡检历史；取消旧恢复轮询后重新读取 latest（无数据时进入空状态提示）。
watch(refreshVersion, () => {
  cancelJob()
  busyAction.value = ''
  loadLatest()
})

onBeforeUnmount(() => {
  disposed = true
  cancelJob()
})
</script>

<template>
  <InspectionControls
    :as-of="asOf"
    :loading="loading"
    :running="running"
    @update:asOf="asOf = $event"
    @run="runInspection"
    @refresh="loadLatest"
  />

  <div v-if="notice" class="notice">{{ notice }}</div>
  <AsyncJobNotice :job="activeJob" title="当前恢复任务" />
  <div v-if="error" class="card error-card">{{ error }}</div>
  <div v-if="info && !run" class="card muted">{{ info }}，点击“运行巡检”开始。</div>
  <div v-if="!run && !loading && !info && !error" class="card muted">暂无巡检结果。</div>

  <template v-if="run">
    <InspectionSummary
      :run="run"
      :filtered-count="filteredAnomalies.length"
      :filter-status="filterStatus"
      :status-counts="statusCounts"
    />

    <section class="card">
      <AnomalyFilterBar
        :status="filterStatus"
        :anomaly-type="filterType"
        :keyword="keyword"
        @update:status="filterStatus = $event"
        @update:anomalyType="filterType = $event"
        @update:keyword="keyword = $event"
      />
      <AnomalyTable :items="filteredAnomalies" :busy-action="busyAction" @recover="recoverAnomaly" />
    </section>
  </template>
</template>
