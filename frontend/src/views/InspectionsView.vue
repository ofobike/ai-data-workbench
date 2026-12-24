<script setup>
import { computed, inject, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { RouterLink } from 'vue-router'
import { api } from '../api'
import { waitForJob } from '../poll'
import {
  ANOMALY_OPTIONS,
  anomalyLabel,
  anomalyStatusLabel,
  compactDetails,
  formatJson,
  jobStatusLabel,
  newIdempotencyKey,
} from '../labels'

const refreshVersion = inject('refreshVersion', ref(0))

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
const activeJob = ref(null)

let disposed = false
let pollToken = 0

const anomalies = computed(() => run.value?.anomalies || [])

const statusCounts = computed(() => {
  const counts = { OPEN: 0, RESOLVED: 0, SUPERSEDED: 0 }
  for (const item of anomalies.value) {
    if (counts[item.status] !== undefined) counts[item.status] += 1
  }
  return counts
})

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
    const data = await api.latestInspection()
    if (!disposed) {
      run.value = data
      info.value = ''
    }
  } catch (err) {
    if (disposed) return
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

async function runInspection() {
  if (running.value) return
  running.value = true
  error.value = ''
  notice.value = ''
  try {
    const data = await api.runInspection(asOf.value.trim() || undefined)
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

async function recoverAnomaly(anomaly) {
  if (busyAction.value || !anomaly.taskKey) return
  busyAction.value = anomaly.anomalyId
  error.value = ''
  notice.value = ''
  const token = ++pollToken
  try {
    const response = await api.recover(anomaly.taskKey, {
      anomalyId: anomaly.anomalyId,
      idempotencyKey: newIdempotencyKey('recover'),
    })
    notice.value = response.reused
      ? `任务已有恢复记录，复用 action：${response.actionId}，job：${response.jobId}`
      : `补采恢复已提交，action：${response.actionId}，job：${response.jobId}`
    activeJob.value = {
      jobId: response.jobId,
      jobType: 'RECOVERY',
      status: response.status,
      mode: response.mode,
    }
    if (response.jobId) {
      const job = await waitForJob(response.jobId, {
        onUpdate: (latest) => {
          if (token === pollToken && !disposed) activeJob.value = latest
        },
        cancelled: () => token !== pollToken || disposed,
      })
      if (token !== pollToken || disposed) return
      if (job.status === 'FAILED') {
        notice.value = `补采恢复失败：${job.errorMessage || '未知错误'}`
      } else {
        notice.value = `补采恢复完成，actionId=${response.actionId}`
      }
      await loadLatest()
      if (token === pollToken && !disposed && job.status !== 'FAILED') {
        notice.value = `补采恢复完成，actionId=${response.actionId}；巡检异常已刷新，重新运行巡检查看最新汇总`
      }
    } else {
      await loadLatest()
    }
  } catch (err) {
    if (token === pollToken && !disposed) error.value = err.message
  } finally {
    if (token === pollToken && !disposed) busyAction.value = ''
  }
}

onMounted(loadLatest)

watch(refreshVersion, () => {
  pollToken += 1
  activeJob.value = null
  loadLatest()
})

onBeforeUnmount(() => {
  disposed = true
  pollToken += 1
})
</script>

<template>
  <section class="card">
    <div class="filters">
      <label>
        可选 asOf（ISO 本地时间）
        <input v-model="asOf" placeholder="例如 2026-10-13T12:00（留空为当前时间）" size="34" />
      </label>
      <button :disabled="running" @click="runInspection">{{ running ? '巡检中...' : '运行巡检' }}</button>
      <button :disabled="loading" @click="loadLatest">刷新最近结果</button>
      <span v-if="loading || running" class="muted">加载中...</span>
    </div>
  </section>

  <div v-if="notice" class="notice">{{ notice }}</div>
  <div v-if="activeJob" class="notice">
    当前恢复任务：{{ activeJob.jobId }}，
    状态：<strong>{{ jobStatusLabel(activeJob.status) }}</strong>
    <span v-if="activeJob.mode" class="tag">{{ activeJob.mode }}</span>
    <span v-if="activeJob.errorMessage" class="error"> {{ activeJob.errorMessage }}</span>
  </div>
  <div v-if="error" class="card error-card">{{ error }}</div>
  <div v-if="info && !run" class="card muted">{{ info }}，点击“运行巡检”开始。</div>
  <div v-if="!run && !loading && !info && !error" class="card muted">暂无巡检结果。</div>

  <template v-if="run">
    <div class="metrics">
      <div class="metric"><span>应有任务</span><strong>{{ run.expectedCount }}</strong></div>
      <div class="metric"><span>有效完成</span><strong>{{ run.validCompletedCount }}</strong></div>
      <div class="metric"><span>异常发现总数</span><strong>{{ run.anomalyCount }}</strong></div>
      <div class="metric"><span>异常任务（去重）</span><strong>{{ run.anomalyTaskCount }}</strong></div>
      <div class="metric">
        <span>当前展示（{{ filterStatus === 'ALL' ? '全部' : anomalyStatusLabel(filterStatus) }}）</span>
        <strong>{{ filteredAnomalies.length }}</strong>
      </div>
      <div class="metric">
        <span>状态分布</span>
        <strong>{{ statusCounts.OPEN }} / {{ statusCounts.RESOLVED }} / {{ statusCounts.SUPERSEDED }}</strong>
        <span class="muted">OPEN / RESOLVED / SUPERSEDED</span>
      </div>
    </div>

    <div class="card">
      <div class="muted">
        runId={{ run.runId }} · status={{ run.status }} · asOf={{ run.asOf || '—' }}
        · startedAt={{ run.startedAt || '—' }} · finishedAt={{ run.finishedAt || '—' }}
      </div>
      <details>
        <summary>巡检 summary JSON</summary>
        <pre>{{ formatJson(run.summary) }}</pre>
      </details>
    </div>

    <section class="card">
      <div class="filters" style="margin-bottom: 8px;">
        <label>
          状态
          <select v-model="filterStatus">
            <option value="OPEN">OPEN 未解决</option>
            <option value="ALL">全部</option>
            <option value="RESOLVED">RESOLVED 已解决</option>
            <option value="SUPERSEDED">SUPERSEDED 已被取代</option>
          </select>
        </label>
        <label>
          异常类型
          <select v-model="filterType">
            <option value="">全部类型</option>
            <option v-for="item in ANOMALY_OPTIONS" :key="item.value" :value="item.value">
              {{ item.label }} ({{ item.value }})
            </option>
          </select>
        </label>
        <label>
          关键字
          <input v-model="keyword" placeholder="taskKey / anomalyId / details" />
        </label>
      </div>

      <div v-if="!filteredAnomalies.length" class="muted">当前筛选条件下没有异常。</div>
      <table v-else>
        <thead>
          <tr>
            <th>anomalyId</th>
            <th>异常类型</th>
            <th>严重级别</th>
            <th>状态</th>
            <th>taskKey</th>
            <th>详情</th>
            <th>检测 / 解决</th>
            <th>操作</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="item in filteredAnomalies" :key="item.anomalyId">
            <td>{{ item.anomalyId }}</td>
            <td>
              {{ anomalyLabel(item.anomalyType) }}
              <span class="muted">({{ item.anomalyType }})</span>
            </td>
            <td><span class="tag">{{ item.severity }}</span></td>
            <td><span :class="['tag', item.status === 'OPEN' ? 'bad' : item.status === 'RESOLVED' ? 'ok' : 'warn']">{{ anomalyStatusLabel(item.status) }}</span></td>
            <td>
              <template v-if="item.taskKey">
                <RouterLink :to="{ path: '/task', query: { taskKey: item.taskKey, anomalyId: item.anomalyId } }">
                  {{ item.taskKey }}
                </RouterLink>
              </template>
              <span v-else class="muted">聚合快照级</span>
            </td>
            <td>
              <div>{{ compactDetails(item.details) }}</div>
              <details>
                <summary>JSON</summary>
                <pre>{{ formatJson(item.details) }}</pre>
              </details>
            </td>
            <td>
              {{ item.detectedAt || '—' }}
              <div class="muted">resolved: {{ item.resolvedAt || '—' }}（{{ item.resolvedBy || '—' }}）</div>
            </td>
            <td>
              <div class="row-gap">
                <RouterLink v-if="item.taskKey" :to="{ path: '/task', query: { taskKey: item.taskKey, anomalyId: item.anomalyId } }">详情</RouterLink>
                <button
                  v-if="item.taskKey && item.status === 'OPEN'"
                  :disabled="!!busyAction"
                  @click="recoverAnomaly(item)"
                >
                  {{ busyAction === item.anomalyId ? '恢复中...' : '补采 / 恢复' }}
                </button>
                <span v-else-if="!item.taskKey" class="muted">无单任务恢复</span>
              </div>
            </td>
          </tr>
        </tbody>
      </table>
    </section>
  </template>
</template>
