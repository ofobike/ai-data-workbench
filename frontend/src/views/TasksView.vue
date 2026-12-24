<script setup>
import { inject, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import { getDimensions } from '@/api/overview'
import { getTasks } from '@/api/tasks'
import TaskFilterForm from '@/components/tasks/TaskFilterForm.vue'
import TaskListTable from '@/components/tasks/TaskListTable.vue'

const route = useRoute()
const refreshVersion = inject('refreshVersion', ref(0))

// 筛选条件与分页参数放在同一个对象里，TaskFilterForm 通过 v-model 更新它，
// 请求时直接展开为 /api/tasks 的查询参数。
const dimensions = ref({ brands: [], assets: [], platforms: [], dates: [] })
const result = ref(null)
const loading = ref(false)
const error = ref('')
const filters = ref(defaultFilters())

let disposed = false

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

// 支持从其他页面带 query 进入：只接受白名单字段，valid 仅允许 true/false，
// 其余值回退默认条件，避免把非法查询透传给后端。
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
    dimensions.value = await getDimensions()
  } catch (err) {
    if (!disposed) error.value = err.message
  }
}

async function loadTasks() {
  loading.value = true
  error.value = ''
  try {
    // 复制当前筛选快照；valid 为空串时删除该参数，让后端按“全部”处理。
    const params = { ...filters.value }
    if (params.valid === '') delete params.valid
    const data = await getTasks(params)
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

// 查询和重置都回到第 1 页；重置会同时清空业务条件、异常类型和关键字。
async function search() {
  filters.value.page = 1
  await loadTasks()
}

async function reset() {
  filters.value = defaultFilters()
  await loadTasks()
}

// 分页由父组件修改 filters.page 后重新请求服务端；越界页码在请求前拦截。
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
  <TaskFilterForm
    v-model="filters"
    :dimensions="dimensions"
    :loading="loading"
    @search="search"
    @reset="reset"
  />

  <div v-if="error" class="card error-card">加载失败：{{ error }}</div>

  <TaskListTable :result="result" :loading="loading" @change-page="changePage" />
</template>
