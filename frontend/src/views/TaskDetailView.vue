<script setup>
import { computed, inject, onBeforeUnmount, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import { api } from '../api'
import { waitForJob } from '../poll'
import {
  anomalyLabel,
  attemptStateLabel,
  formatJson,
  jobStatusLabel,
  newIdempotencyKey,
} from '../labels'

const route = useRoute()
const refreshVersion = inject('refreshVersion', ref(0))

const detail = ref(null)
const loading = ref(false)
const error = ref('')
const notice = ref('')
const busyAction = ref('')
const activeJob = ref(null)

const taskKey = computed(() => (typeof route.query.taskKey === 'string' ? route.query.taskKey : ''))
const incomingAnomalyId = computed(() =>
  typeof route.query.anomalyId === 'string' ? route.query.anomalyId : '',
)

let disposed = false
let pollToken = 0

async function loadDetail() {
  if (!taskKey.value) {
    detail.value = null
    error.value = '缺少 taskKey，请从任务列表进入详情。'
    return
  }
  loading.value = true
  error.value = ''
  try {
    const data = await api.taskDetail(taskKey.value)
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

async function trackJob(jobId, { onDone = '异步任务完成', onFailed = '异步任务' } = {}) {
  const token = ++pollToken
  const job = await waitForJob(jobId, {
    onUpdate: (latest) => {
      if (token === pollToken && !disposed) {
        activeJob.value = latest
      }
    },
    cancelled: () => token !== pollToken || disposed,
  })
  if (token !== pollToken || disposed) return
  if (job.status === 'FAILED') {
    notice.value = `${onFailed}失败：${job.errorMessage || '未知错误'}`
  } else {
    notice.value = onDone
  }
  await loadDetail()
}

async function reanalyzeCapture(capture) {
  if (busyAction.value) return
  busyAction.value = `reanalyze-${capture.captureId}`
  error.value = ''
  notice.value = ''
  try {
    const response = await api.reanalyze(capture.captureId, newIdempotencyKey('reparse'))
    notice.value = response.reused
      ? `同一 capture 已有活跃解析任务，复用 job：${response.job.jobId}`
      : `重新解析已提交，job：${response.job.jobId}`
    activeJob.value = response.job
    if (response.job?.jobId) {
      await trackJob(response.job.jobId, {
        onDone: '重新解析完成，结果已刷新',
        onFailed: '重新解析',
      })
    }
  } catch (err) {
    if (!disposed) error.value = err.message
  } finally {
    if (!disposed) busyAction.value = ''
  }
}

async function recoverTask() {
  if (busyAction.value) return
  busyAction.value = 'recover'
  error.value = ''
  notice.value = ''
  try {
    const response = await api.recover(taskKey.value, {
      anomalyId: incomingAnomalyId.value || undefined,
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
      await trackJob(response.jobId, {
        onDone: '补采恢复完成，结果已刷新',
        onFailed: '补采恢复',
      })
    } else {
      await loadDetail()
    }
  } catch (err) {
    if (!disposed) error.value = err.message
  } finally {
    if (!disposed) busyAction.value = ''
  }
}

watch(
  () => route.query.taskKey,
  () => {
    pollToken += 1
    activeJob.value = null
    notice.value = ''
    error.value = ''
    loadDetail()
  },
  { immediate: true },
)

watch(refreshVersion, () => {
  loadDetail()
})

onBeforeUnmount(() => {
  disposed = true
  pollToken += 1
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
  <div v-if="activeJob" class="notice">
    当前异步任务：{{ activeJob.jobId }}，
    状态：<strong>{{ jobStatusLabel(activeJob.status) }}</strong>
    <span v-if="activeJob.mode" class="tag">{{ activeJob.mode }}</span>
    <span v-if="activeJob.errorMessage" class="error"> {{ activeJob.errorMessage }}</span>
  </div>
  <div v-if="error" class="card error-card">{{ error }}</div>
  <div v-if="loading && !detail" class="card muted">加载中...</div>

  <template v-if="detail">
    <div class="card">
      <h3>任务信息</h3>
      <dl class="kv">
        <dt>taskKey</dt>
        <dd>{{ detail.expectedTask.taskKey }}</dd>
        <dt>提问</dt>
        <dd>{{ detail.expectedTask.question }}</dd>
        <dt>资产</dt>
        <dd>{{ detail.asset?.assetName || detail.expectedTask.assetId }}（{{ detail.expectedTask.assetId }}）</dd>
        <dt>品牌</dt>
        <dd>{{ detail.asset?.brandName || detail.expectedTask.brandId }}</dd>
        <dt>平台 / 日期</dt>
        <dd>{{ detail.expectedTask.platform }} / {{ detail.expectedTask.businessDate }}</dd>
        <dt>交付时限</dt>
        <dd>{{ detail.expectedTask.analysisDueAt || '—' }}（priority：{{ detail.expectedTask.priority || '—' }}）</dd>
        <dt>意图</dt>
        <dd>{{ detail.intent?.intentType || detail.expectedTask.intentId }} / {{ detail.intent?.scenario || '—' }}</dd>
        <dt>执行历史</dt>
        <dd>尝试 {{ detail.attemptCount }} 次，采集 {{ detail.captureCount }} 条，分析 {{ detail.analysisCount }} 个版本</dd>
        <dt>当前异常</dt>
        <dd>
          <template v-if="detail.anomalies?.length">
            <span v-for="code in detail.anomalies" :key="code" class="tag warn">{{ anomalyLabel(code) }}</span>
          </template>
          <span v-else class="muted">无 OPEN 异常</span>
        </dd>
      </dl>
    </div>

    <div class="card">
      <h3>有效性校验</h3>
      <div class="row-gap">
        <span :class="['tag', detail.validity.validResult ? 'ok' : 'bad']">
          {{ detail.validity.validResult ? '有效完成' : '未有效完成' }}
        </span>
        <span :class="['tag', detail.validity.captureValid ? 'ok' : 'bad']">采集有效：{{ detail.validity.captureValid }}</span>
        <span :class="['tag', detail.validity.evidenceValid ? 'ok' : 'bad']">证据有效：{{ detail.validity.evidenceValid }}</span>
        <span :class="['tag', detail.validity.citationValid ? 'ok' : 'bad']">引用有效：{{ detail.validity.citationValid }}</span>
      </div>
      <ul v-if="detail.validity.issues?.length">
        <li v-for="issue in detail.validity.issues" :key="issue" class="error">{{ issue }}</li>
      </ul>
    </div>

    <div class="card">
      <h3>原始回答与重新解析</h3>
      <div v-if="!detail.captures?.length" class="muted">暂无采集记录。</div>
      <div v-for="capture in detail.captures" :key="capture.captureId" class="card">
        <div class="row-gap" style="justify-content: space-between;">
          <strong>{{ capture.captureId }}</strong>
          <span class="muted">
            {{ capture.capturedAt || '—' }} / {{ capture.sourceKind || '—' }} /
            payloadValid={{ capture.payloadValid }}
          </span>
        </div>
        <div>
          来源：
          <a v-if="capture.sourceUrl" :href="capture.sourceUrl" target="_blank" rel="noopener noreferrer">
            {{ capture.sourceUrl }}
          </a>
          <span v-else class="muted">—</span>
        </div>
        <pre>{{ capture.rawAnswer }}</pre>
        <button :disabled="!!busyAction" @click="reanalyzeCapture(capture)">
          {{ busyAction === `reanalyze-${capture.captureId}` ? '解析中...' : '重新解析' }}
        </button>
      </div>
    </div>

    <div class="card">
      <h3>结构化分析结果</h3>
      <div v-if="!detail.analysisResults?.length" class="muted">暂无分析结果。</div>
      <div v-for="item in detail.analysisResults" :key="item.resultId" class="card">
        <div class="row-gap" style="justify-content: space-between;">
          <strong>
            版本 v{{ item.resultVersion }}
            <span v-if="item.superseded" class="tag warn">旧版本（已被取代）</span>
            <span v-else class="tag ok">当前最新</span>
            <span class="tag">{{ item.modelMode }}</span>
            <span class="tag">{{ item.modelName || '—' }}</span>
          </strong>
          <span class="muted">{{ item.analyzedAt || '—' }}</span>
        </div>
        <dl class="kv">
          <dt>摘要</dt>
          <dd>{{ item.summary || '—' }}</dd>
          <dt>提及 / 推荐 / 情感</dt>
          <dd>{{ item.brandMentioned }} / {{ item.recommended }} / {{ item.sentiment || '—' }}</dd>
          <dt>证据原文</dt>
          <dd>{{ item.evidenceText || '—' }}</dd>
          <dt>引用链接</dt>
          <dd>
            <template v-if="item.citationUrls?.length">
              <div v-for="url in item.citationUrls" :key="url">
                <a :href="url" target="_blank" rel="noopener noreferrer">{{ url }}</a>
              </div>
            </template>
            <span v-else class="muted">无</span>
          </dd>
          <dt>风险标记</dt>
          <dd>
            <template v-if="item.riskFlags?.length">
              <span v-for="flag in item.riskFlags" :key="flag" class="tag warn">{{ flag }}</span>
            </template>
            <span v-else class="muted">无</span>
          </dd>
          <dt>校验</dt>
          <dd>
            <span :class="['tag', item.evidenceValid ? 'ok' : 'bad']">证据：{{ item.evidenceValid }}</span>
            <span :class="['tag', item.citationValid ? 'ok' : 'bad']">引用：{{ item.citationValid }}</span>
            <span v-if="item.validationIssues?.length" class="error">{{ item.validationIssues.join(', ') }}</span>
          </dd>
        </dl>
      </div>
    </div>

    <div class="grid-2">
      <div class="card">
        <h3>执行历史（task_attempts）</h3>
        <div v-if="!detail.attempts?.length" class="muted">暂无执行尝试。</div>
        <table v-else>
          <thead>
            <tr>
              <th>#</th>
              <th>状态</th>
              <th>重试</th>
              <th>错误码</th>
              <th>入队 / 完成</th>
              <th>worker</th>
              <th>来源模式</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="attempt in detail.attempts" :key="attempt.attemptId">
              <td>{{ attempt.attemptNo }}</td>
              <td>{{ attemptStateLabel(attempt.state) }} <span class="muted">({{ attempt.state }})</span></td>
              <td>{{ attempt.retryCount }}</td>
              <td>{{ attempt.errorCode || '—' }}</td>
              <td>{{ attempt.queuedAt || '—' }} / {{ attempt.finishedAt || '—' }}</td>
              <td>{{ attempt.workerId || '—' }}</td>
              <td>{{ attempt.sourceMode || '—' }}</td>
            </tr>
          </tbody>
        </table>
      </div>

      <div class="card">
        <h3>离线补采 / 恢复</h3>
        <p v-if="incomingAnomalyId" class="muted">来自巡检的 anomalyId：{{ incomingAnomalyId }}</p>
        <p v-if="detail.recoveryFixture?.available">
          可用补采输入：mode={{ detail.recoveryFixture.recoveryMode }}，
          期望提及={{ detail.recoveryFixture.expectedMentioned }}，
          notes={{ detail.recoveryFixture.notes || '—' }}
        </p>
        <p v-else class="muted">该任务没有 recovery_fixture，无法执行离线补采。</p>
        <button :disabled="!!busyAction || !detail.recoveryFixture?.available" @click="recoverTask">
          {{ busyAction === 'recover' ? '恢复中...' : '执行补采 / 恢复' }}
        </button>

        <h4>恢复动作记录</h4>
        <div v-if="!detail.recoveryActions?.length" class="muted">暂无恢复动作。</div>
        <div v-for="action in detail.recoveryActions" :key="action.actionId" class="card">
          <div>
            <strong>{{ action.actionId }}</strong>
            <span class="tag">{{ action.status }}</span>
            <span class="muted">{{ action.actionType }} / {{ action.createdAt || '—' }}</span>
          </div>
          <div class="muted">jobId={{ action.jobId }} anomalyId={{ action.anomalyId || '—' }}</div>
          <div>{{ action.message || '—' }}</div>
          <details>
            <summary>beforeState</summary>
            <pre>{{ formatJson(action.beforeState) }}</pre>
          </details>
          <details>
            <summary>afterState</summary>
            <pre>{{ formatJson(action.afterState) }}</pre>
          </details>
        </div>
      </div>
    </div>

    <div class="card">
      <h3>异步任务历史（jobs）</h3>
      <div v-if="!detail.jobs?.length" class="muted">暂无异步任务。</div>
      <table v-else>
        <thead>
          <tr>
            <th>jobId</th>
            <th>类型</th>
            <th>状态</th>
            <th>模式</th>
            <th>结果 ID</th>
            <th>错误信息</th>
            <th>创建 / 开始 / 结束</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="job in detail.jobs" :key="job.jobId">
            <td>{{ job.jobId }}</td>
            <td>{{ job.jobType }}</td>
            <td>{{ jobStatusLabel(job.status) }} <span class="muted">({{ job.status }})</span></td>
            <td>{{ job.mode }}</td>
            <td>{{ job.resultId || '—' }}</td>
            <td class="error">{{ job.errorMessage || '—' }}</td>
            <td>{{ job.createdAt || '—' }} / {{ job.startedAt || '—' }} / {{ job.finishedAt || '—' }}</td>
          </tr>
        </tbody>
      </table>
    </div>
  </template>
</template>
