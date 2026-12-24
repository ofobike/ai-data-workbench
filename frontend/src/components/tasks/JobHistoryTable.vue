<script setup>
import { jobStatusLabel } from '@/constants/labels'

// 异步任务历史用于事后追查失败原因：errorMessage、mode、resultId 与时间点都落库可查。
defineProps({
  jobs: { type: Array, default: () => [] },
})
</script>

<template>
  <div class="card">
    <h3>异步任务历史（jobs）</h3>
    <div v-if="!jobs.length" class="muted">暂无异步任务。</div>
    <table v-else>
      <thead>
        <tr>
          <th>jobId</th>
          <th>类型</th>
          <th>状态</th>
          <th>模式</th>
          <th>结果 ID</th>
          <th>错误信息</th>
          <th>创建 / 开始 / 结束</th>
        </tr>
      </thead>
      <tbody>
        <tr v-for="job in jobs" :key="job.jobId">
          <td>{{ job.jobId }}</td>
          <td>{{ job.jobType }}</td>
          <td>{{ jobStatusLabel(job.status) }} <span class="muted">({{ job.status }})</span></td>
          <td>{{ job.mode }}</td>
          <td>{{ job.resultId || '—' }}</td>
          <td class="error">{{ job.errorMessage || '—' }}</td>
          <td>{{ job.createdAt || '—' }} / {{ job.startedAt || '—' }} / {{ job.finishedAt || '—' }}</td>
        </tr>
      </tbody>
    </table>
  </div>
</template>
