<script setup>
import { RouterLink } from 'vue-router'

// 顶部栏只负责展示健康信息和上抛动作；导入/刷新请求由 App.vue → composable 处理。
defineProps({
  health: { type: Object, default: null },
  healthError: { type: String, default: '' },
  importing: { type: Boolean, default: false },
})

const emit = defineEmits(['import-seed', 'refresh'])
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
      <button :disabled="importing" @click="emit('import-seed')">
        {{ importing ? '导入中...' : '加载测试数据' }}
      </button>
      <button @click="emit('refresh')">刷新状态</button>
    </div>
  </header>
</template>
