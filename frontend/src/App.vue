<script setup>
import { onMounted, provide, ref } from 'vue'
import { RouterLink, RouterView } from 'vue-router'
import { api } from './api'
import { formatJson } from './labels'

const health = ref(null)
const healthError = ref('')
const importing = ref(false)
const importResult = ref(null)
const importError = ref('')
const refreshVersion = ref(0)

provide('refreshVersion', refreshVersion)

async function loadHealth() {
  try {
    health.value = await api.health()
    healthError.value = ''
  } catch (err) {
    health.value = null
    healthError.value = err.message
  }
}

async function importSeed() {
  if (importing.value) return
  importing.value = true
  importError.value = ''
  try {
    importResult.value = await api.importSeed()
    refreshVersion.value += 1
    await loadHealth()
  } catch (err) {
    importResult.value = null
    importError.value = err.message
  } finally {
    importing.value = false
  }
}

onMounted(loadHealth)
</script>

<template>
  <header class="topbar">
    <div class="brand-block">
      <h1>AI 数据采集与分析工作台</h1>
      <div class="muted">Vue 3 前端 · Spring Boot 后端</div>
    </div>

    <nav class="nav">
      <RouterLink to="/">总览</RouterLink>
      <RouterLink to="/tasks">任务列表</RouterLink>
      <RouterLink to="/inspections">巡检与修复</RouterLink>
    </nav>

    <div class="health-bar">
      <span v-if="health">
        模式：<span class="tag">{{ health.analysisMode }}</span>
        模型：{{ health.modelName }}
        环境：{{ (health.activeProfiles || []).join(',') || '-' }}
        数据：{{ health.dataLoaded ? `已加载（${health.expectedTasks} 个应有任务）` : '未加载' }}
      </span>
      <span v-else-if="healthError" class="error">健康检查失败：{{ healthError }}</span>
      <span v-else class="muted">健康检查中...</span>
      <button :disabled="importing" @click="importSeed">{{ importing ? '导入中...' : '加载测试数据' }}</button>
      <button @click="loadHealth">刷新状态</button>
    </div>
  </header>

  <div v-if="importError" class="card error-card">导入失败：{{ importError }}</div>
  <div v-if="importResult" class="card">
    <strong>种子数据导入完成：</strong>{{ importResult.expectedTasks }} 个应有任务，耗时 {{ importResult.durationMs }} ms
    <span class="tag">{{ importResult.status }}</span>
    <details>
      <summary>各表行数</summary>
      <pre>{{ formatJson(importResult.tables) }}</pre>
    </details>
  </div>

  <main class="page">
    <RouterView />
  </main>
</template>
