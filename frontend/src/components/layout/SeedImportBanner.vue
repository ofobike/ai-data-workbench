<script setup>
import { formatJson } from '@/utils/format'

// 导入结果由 App.vue 传入；details 保留各表行数，方便演示时核对 9 张表导入结果。
defineProps({
  error: { type: String, default: '' },
  result: { type: Object, default: null },
})
</script>

<template>
  <div v-if="error" class="card error-card">导入失败：{{ error }}</div>
  <div v-if="result" class="card">
    <strong>种子数据导入完成：</strong>{{ result.expectedTasks }} 个应有任务，耗时 {{ result.durationMs }} ms
    <span class="tag">{{ result.status }}</span>
    <details>
      <summary>各表行数</summary>
      <pre>{{ formatJson(result.tables) }}</pre>
    </details>
  </div>
</template>
