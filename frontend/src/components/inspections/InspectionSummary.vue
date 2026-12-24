<script setup>
import MetricCard from '@/components/common/MetricCard.vue'
import { anomalyStatusLabel } from '@/constants/labels'
import { formatJson } from '@/utils/format'

// 指标和 summary JSON 都来自同一次后端巡检结果。
// 注意 filteredCount 只是前端本地筛选后的条数，不改变后端 run.anomalyCount 总量。
defineProps({
  run: { type: Object, required: true },
  filteredCount: { type: Number, default: 0 },
  filterStatus: { type: String, default: 'OPEN' },
  statusCounts: { type: Object, required: true },
})
</script>

<template>
  <div class="metrics">
    <MetricCard label="应有任务" :value="run.expectedCount" />
    <MetricCard label="有效完成" :value="run.validCompletedCount" />
    <MetricCard label="异常发现总数" :value="run.anomalyCount" />
    <MetricCard label="异常任务（去重）" :value="run.anomalyTaskCount" />
    <MetricCard
      :label="`当前展示（${filterStatus === 'ALL' ? '全部' : anomalyStatusLabel(filterStatus)}）`"
      :value="filteredCount"
    />
    <MetricCard
      label="状态分布"
      :value="`${statusCounts.OPEN} / ${statusCounts.RESOLVED} / ${statusCounts.SUPERSEDED}`"
      hint="OPEN / RESOLVED / SUPERSEDED"
    />
  </div>

  <div class="card">
    <div class="muted">
      runId={{ run.runId }} · status={{ run.status }} · asOf={{ run.asOf || '—' }}
      · startedAt={{ run.startedAt || '—' }} · finishedAt={{ run.finishedAt || '—' }}
    </div>
    <details>
      <summary>巡检 summary JSON</summary>
      <pre>{{ formatJson(run.summary) }}</pre>
    </details>
  </div>
</template>
