<script setup>
import { formatRate } from '@/utils/format'

// 总览按平台/品牌/日期复用同一张对比表；rows 对应后端 BreakdownItem。
// 提及率使用父组件传入的已完成筛选范围，不在组件里重新计算。
defineProps({
  title: { type: String, required: true },
  rows: { type: Array, default: () => [] },
})
</script>

<template>
  <div class="card">
    <h3>{{ title }}</h3>
    <div v-if="!rows.length" class="muted">暂无数据</div>
    <table v-else>
      <thead>
        <tr>
          <th>维度</th>
          <th>应有任务</th>
          <th>有效完成</th>
          <th>完成率</th>
          <th>提及数</th>
          <th>提及率</th>
        </tr>
      </thead>
      <tbody>
        <tr v-for="row in rows" :key="row.key">
          <td>{{ row.label || row.key }}</td>
          <td>{{ row.expectedTasks }}</td>
          <td>{{ row.validCompleted }}</td>
          <td>{{ formatRate(row.completionRate) }}</td>
          <td>{{ row.mentionedCount }}</td>
          <td>{{ formatRate(row.mentionRate) }}</td>
        </tr>
      </tbody>
    </table>
  </div>
</template>
