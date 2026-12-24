<script setup>
import { inject, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import { api } from '../api'
import DomainFilters from '../components/DomainFilters.vue'
import {
  ANOMALY_OPTIONS,
  LATEST_STATE_OPTIONS,
  anomalyLabel,
  attemptStateLabel,
} from '../labels'

const route = useRoute()
const refreshVersion = inject('refreshVersion', ref(0))

const dimensions = ref({ brands: [], assets: [], platforms: [], dates: [] })
const result = ref(null)
const loading = ref(false)
const error = ref('')

function defaultFilters() {
  return {
    brandId: '',
    assetId: '',
    platform: '',
    date: '',
    latestState: '',
    anomalyType: '',
    valid: '',
    q: '',
    page: 1,
    size: 20,
  }
}

const filters = ref(defaultFilters())
let disposed = false

function applyRouteQuery() {
  const query = route.query
  const next = defaultFilters()
  for (const key of ['brandId', 'assetId', 'platform', 'date', 'latestState', 'anomalyType', 'q']) {
    if (typeof query[key] === 'string') next[key] = query[key]
  }
  if (query.valid === 'true' || query.valid === 'false') next.valid = query.valid
  filters.value = next
}

async function loadDimensions() {
  try {
    dimensions.value = await api.dimensions()
  } catch (err) {
    if (!disposed) error.value = err.message
  }
}

async function loadTasks() {
  loading.value = true
  error.value = ''
  try {
    const params = { ...filters.value }
    if (params.valid === '') delete params.valid
    const data = await api.tasks(params)
    if (!disposed) result.value = data
  } catch (err) {
    if (!disposed) {
      error.value = err.message
      result.value = null
    }
  } finally {
    if (!disposed) loading.value = false
  }
}

async function search() {
  filters.value.page = 1
  await loadTasks()
}

async function reset() {
  filters.value = defaultFilters()
  await loadTasks()
}

async function changePage(page) {
  if (loading.value) return
  const totalPages = result.value?.totalPages || 0
  if (page < 1 || (totalPages && page > totalPages)) return
  filters.value.page = page
  await loadTasks()
}

onMounted(async () => {
  applyRouteQuery()
  await loadDimensions()
  await loadTasks()
})

watch(refreshVersion, async () => {
  await loadTasks()
})

onBeforeUnmount(() => {
  disposed = true
})
</script>

<template>
  <section class="card">
    <form class="filters" @submit.prevent="search">
      <DomainFilters v-model="filters" :dimensions="dimensions" />

      <label>
        有效完成
        <select v-model="filters.valid">
          <option value="">全部</option>
          <option value="true">是</option>
          <option value="false">否</option>
        </select>
      </label>

      <label>
        最新执行状态
        <select v-model="filters.latestState">
          <option value="">全部</option>
          <option v-for="item in LATEST_STATE_OPTIONS" :key="item.value" :value="item.value">
            {{ item.label }}
          </option>
        </select>
      </label>

      <label>
        异常类型
        <select v-model="filters.anomalyType">
          <option value="">全部</option>
          <option v-for="item in ANOMALY_OPTIONS" :key="item.value" :value="item.value">
            {{ item.label }} ({{ item.value }})
          </option>
        </select>
      </label>

      <label>
        关键字
        <input v-model="filters.q" placeholder="taskKey / 资产 / 提问" @keyup.enter="search" />
      </label>

      <button type="submit" :disabled="loading">查询</button>
      <button type="button" :disabled="loading" @click="reset">重置</button>
    </form>
  </section>

  <div v-if="error" class="card error-card">加载失败：{{ error }}</div>

  <section class="card">
    <div class="row-gap" style="justify-content: space-between; margin-bottom: 8px;">
      <div>
        <strong>任务列表</strong>
        <span v-if="result" class="muted">共 {{ result.total }} 条，第 {{ result.page }} / {{ result.totalPages || 1 }} 页</span>
        <span v-if="loading" class="muted">加载中...</span>
      </div>
      <span class="muted">业务键格式：asset_id|platform|business_date</span>
    </div>

    <div v-if="result && result.items?.length">
      <table>
        <thead>
          <tr>
            <th>任务键 taskKey</th>
            <th>品牌 / 产品</th>
            <th>平台</th>
            <th>日期</th>
            <th>提问</th>
            <th>最新状态</th>
            <th>尝试</th>
            <th>失败原因</th>
            <th>有效完成</th>
            <th>提及</th>
            <th>OPEN 异常</th>
            <th></th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="row in result.items" :key="row.taskKey">
            <td>
              <RouterLink :to="{ path: '/task', query: { taskKey: row.taskKey } }">{{ row.taskKey }}</RouterLink>
            </td>
            <td>{{ row.brandName || row.brandId }} / {{ row.assetName || row.assetId }}</td>
            <td>{{ row.platform }}</td>
            <td>{{ row.businessDate }}</td>
            <td>{{ row.question }}</td>
            <td>
              {{ attemptStateLabel(row.latestAttemptState) }}
              <span v-if="row.latestAttemptNo" class="muted">#{{ row.latestAttemptNo }}</span>
            </td>
            <td>{{ row.attemptCount }}</td>
            <td>{{ row.latestErrorCode || '—' }}</td>
            <td><span :class="['tag', row.validCompleted ? 'ok' : 'bad']">{{ row.validCompleted ? '有效完成' : '未完成' }}</span></td>
            <td>{{ row.mentioned ? '是' : '否' }}</td>
            <td>
              <template v-if="row.anomalies?.length">
                <span v-for="code in row.anomalies" :key="code" class="tag warn">{{ anomalyLabel(code) }}</span>
              </template>
              <span v-else class="muted">—</span>
            </td>
            <td>
              <RouterLink :to="{ path: '/task', query: { taskKey: row.taskKey } }">详情</RouterLink>
            </td>
          </tr>
        </tbody>
      </table>

      <div class="pagination">
        <button :disabled="loading || filters.page <= 1" @click="changePage(filters.page - 1)">上一页</button>
        <span>第 {{ filters.page }} / {{ result.totalPages || 1 }} 页</span>
        <button :disabled="loading || filters.page >= (result.totalPages || 1)" @click="changePage(filters.page + 1)">下一页</button>
      </div>
    </div>

    <div v-else-if="result" class="muted">没有符合条件的任务。</div>
    <div v-else-if="!loading" class="muted">暂无任务数据，请点击右上角加载测试数据。</div>
  </section>
</template>
