<script setup>
import { computed, inject, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { api } from '../api'
import DomainFilters from '../components/DomainFilters.vue'
import BreakdownTable from '../components/BreakdownTable.vue'
import { anomalyLabel, formatRate } from '../labels'

const refreshVersion = inject('refreshVersion', ref(0))

const dimensions = ref({ brands: [], assets: [], platforms: [], dates: [] })
const filters = ref({ brandId: '', assetId: '', platform: '', date: '' })
const overview = ref(null)
const loading = ref(false)
const error = ref('')

let disposed = false
let loadSeq = 0

function emptyDimensions() {
  return { brands: [], assets: [], platforms: [], dates: [] }
}

async function loadDimensions() {
  try {
    dimensions.value = await api.dimensions()
  } catch (err) {
    if (!disposed) error.value = err.message
  }
}

async function loadOverview() {
  const seq = ++loadSeq
  loading.value = true
  error.value = ''
  try {
    const data = await api.overview(filters.value)
    if (seq === loadSeq && !disposed) overview.value = data
  } catch (err) {
    if (seq === loadSeq && !disposed) error.value = err.message
  } finally {
    if (seq === loadSeq && !disposed) loading.value = false
  }
}

const anomalyRows = computed(() =>
  Object.entries(overview.value?.anomalyBreakdown || {}).map(([key, count]) => ({
    key,
    label: anomalyLabel(key),
    count,
  })),
)

async function refresh() {
  await loadDimensions()
  await loadOverview()
}

watch(filters, () => loadOverview(), { deep: true })
watch(refreshVersion, async () => {
  await loadDimensions()
  await loadOverview()
})

onMounted(async () => {
  await loadDimensions()
  await loadOverview()
})

onBeforeUnmount(() => {
  disposed = true
})
</script>

<template>
  <section class="card">
    <div class="filters">
      <DomainFilters v-model="filters" :dimensions="dimensions" />
      <button :disabled="loading" @click="refresh">刷新</button>
      <span v-if="loading" class="muted">加载中...</span>
      <RouterLink to="/tasks">查看任务列表</RouterLink>
      <RouterLink to="/inspections">巡检与修复</RouterLink>
    </div>
  </section>

  <div v-if="error" class="card error-card">加载失败：{{ error }}</div>

  <div v-if="overview" class="metrics">
    <div class="metric"><span>应有任务</span><strong>{{ overview.expectedTasks }}</strong></div>
    <div class="metric"><span>有效完成</span><strong>{{ overview.validCompleted }}</strong></div>
    <div class="metric"><span>未完成</span><strong>{{ overview.incompleteTasks }}</strong></div>
    <div class="metric"><span>异常任务（去重）</span><strong>{{ overview.anomalyTasks }}</strong></div>
    <div class="metric"><span>完成率</span><strong>{{ formatRate(overview.completionRate) }}</strong></div>
    <div class="metric">
      <span>整体提及率（有效完成分母）</span>
      <strong>{{ formatRate(overview.mentionRate) }}</strong>
      <span class="muted">{{ overview.mentionedCount }} / {{ overview.validCompleted }}</span>
    </div>
  </div>

  <div v-if="overview && overview.expectedTasks === 0" class="card muted">
    当前筛选范围没有应有任务；请点击右上角“加载测试数据”或调整筛选条件。
  </div>

  <template v-if="overview">
    <div class="grid-2">
      <BreakdownTable title="按平台对比（提及率 / 完成率）" :rows="overview.byPlatform || []" />
      <BreakdownTable title="按品牌对比（提及率 / 完成率）" :rows="overview.byBrand || []" />
      <BreakdownTable title="按监测日期对比（提及率 / 完成率）" :rows="overview.byDate || []" />
      <div class="card">
        <h3>当前 OPEN 异常按类型统计</h3>
        <div v-if="!anomalyRows.length" class="muted">当前筛选范围没有 OPEN 异常</div>
        <table v-else>
          <thead>
            <tr>
              <th>异常类型</th>
              <th>数量</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="row in anomalyRows" :key="row.key">
              <td>{{ row.label }} <span class="muted">({{ row.key }})</span></td>
              <td>{{ row.count }}</td>
            </tr>
          </tbody>
        </table>
      </div>
    </div>
  </template>

  <div v-else-if="!loading" class="card muted">暂无总览数据。</div>
</template>
