<script setup>
import { inject, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import { getDimensions } from '@/api/overview'
import { getTasks } from '@/api/tasks'
import TaskFilterForm from '@/components/tasks/TaskFilterForm.vue'
import TaskListTable from '@/components/tasks/TaskListTable.vue'

const route = useRoute()
const refreshVersion = inject('refreshVersion', ref(0))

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
