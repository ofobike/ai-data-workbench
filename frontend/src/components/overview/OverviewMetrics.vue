<script setup>
import MetricCard from '@/components/common/MetricCard.vue'
import { formatRate } from '@/utils/format'

// 总览 KPI 与 OverviewResponse 一一对应；提及率分母固定为有效完成数。
defineProps({
  overview: { type: Object, required: true },
})
</script>

<template>
  <div class="metrics">
    <MetricCard label="应有任务" :value="overview.expectedTasks" />
    <MetricCard label="有效完成" :value="overview.validCompleted" />
    <MetricCard label="未完成" :value="overview.incompleteTasks" />
    <MetricCard label="异常任务（去重）" :value="overview.anomalyTasks" />
    <MetricCard label="完成率" :value="formatRate(overview.completionRate)" />
    <MetricCard
      label="整体提及率（有效完成分母）"
      :value="formatRate(overview.mentionRate)"
      :hint="`${overview.mentionedCount} / ${overview.validCompleted}`"
    />
  </div>
</template>
