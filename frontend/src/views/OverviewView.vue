<script setup>
import { computed, inject, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { RouterLink } from 'vue-router'
import { getDimensions, getOverview } from '@/api/overview'
import DomainFilters from '@/components/filters/DomainFilters.vue'
import BreakdownTable from '@/components/overview/BreakdownTable.vue'
import OverviewMetrics from '@/components/overview/OverviewMetrics.vue'
import AnomalyBreakdownTable from '@/components/overview/AnomalyBreakdownTable.vue'
import { anomalyLabel } from '@/constants/labels'

const refreshVersion = inject('refreshVersion', ref(0))

// 页面状态：dimensions 为筛选选项，filters 为当前筛选条件，overview 为后端按条件计算的汇总。
// loading/error 单独维护，避免切换筛选时清空已有数据造成页面闪烁。
const dimensions = ref({ brands: [], assets: [], platforms: [], dates: [] })
const filters = ref({ brandId: '', assetId: '', platform: '', date: '' })
const overview = ref(null)
const loading = ref(false)
const error = ref('')

let disposed = false
// 筛选变化可能并发触发多次请求，用递增序号丢弃过期响应，防止慢请求覆盖新筛选结果。
let loadSeq = 0

// 维度和总览分开请求：维度失败只影响筛选选项提示，不阻断已有总览数据展示。
async function loadDimensions() {
  try {
    dimensions.value = await getDimensions()
  } catch (err) {
    if (!disposed) error.value = err.message
  }
}

async function loadOverview() {
  const seq = ++loadSeq
  loading.value = true
  error.value = ''
  try {
    const data = await getOverview(filters.value)
    if (seq === loadSeq && !disposed) overview.value = data
  } catch (err) {
    if (seq === loadSeq && !disposed) error.value = err.message
  } finally {
    if (seq === loadSeq && !disposed) loading.value = false
  }
}

// 后端 anomalyBreakdown 是 code -> count 的 map，这里转成表格行并补中文文案。
const anomalyRows = computed(() =>
  Object.entries(overview.value?.anomalyBreakdown || {}).map(([key, count]) => ({
    key,
    label: anomalyLabel(key),
    count,
  })),
)

// 手动刷新同时刷新筛选维度和当前总览；筛选变化只需重新计算总览。
async function refresh() {
  await loadDimensions()
  await loadOverview()
}

// 任意筛选字段变化立即请求最新总览；seed 导入后通过 refreshVersion 触发整页刷新。
watch(filters, () => loadOverview(), { deep: true })
watch(refreshVersion, async () => {
  await loadDimensions()
  await loadOverview()
})

onMounted(async () => {
  await loadDimensions()
  await loadOverview()
})

// 组件卸载后不再写回 ref，避免异步响应造成内存/界面异常。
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

  <OverviewMetrics v-if="overview" :overview="overview" />

  <div v-if="overview && overview.expectedTasks === 0" class="card muted">
    当前筛选范围没有应有任务；请点击右上角“加载测试数据”或调整筛选条件。
  </div>

  <template v-if="overview">
    <div class="grid-2">
      <BreakdownTable title="按平台对比（提及率 / 完成率）" :rows="overview.byPlatform || []" />
      <BreakdownTable title="按品牌对比（提及率 / 完成率）" :rows="overview.byBrand || []" />
      <BreakdownTable title="按监测日期对比（提及率 / 完成率）" :rows="overview.byDate || []" />
      <AnomalyBreakdownTable :rows="anomalyRows" />
    </div>
  </template>

  <div v-else-if="!loading" class="card muted">暂无总览数据。</div>
</template>
