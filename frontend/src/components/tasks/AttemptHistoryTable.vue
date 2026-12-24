<script setup>
import { attemptStateLabel } from '@/constants/labels'

// 执行历史直接展示 task_attempts 行；注意 attempt 行数不是业务完成量，
// 有效完成由上方 ValidityCard/TaskFactService 按最新 attempt 与证据校验计算。
defineProps({
  attempts: { type: Array, default: () => [] },
})
</script>

<template>
  <div class="card">
    <h3>执行历史（task_attempts）</h3>
    <div v-if="!attempts.length" class="muted">暂无执行尝试。</div>
    <table v-else>
      <thead>
        <tr>
          <th>#</th>
          <th>状态</th>
          <th>重试</th>
          <th>错误码</th>
          <th>入队 / 完成</th>
          <th>worker</th>
          <th>来源模式</th>
        </tr>
      </thead>
      <tbody>
        <tr v-for="attempt in attempts" :key="attempt.attemptId">
          <td>{{ attempt.attemptNo }}</td>
          <td>{{ attemptStateLabel(attempt.state) }} <span class="muted">({{ attempt.state }})</span></td>
          <td>{{ attempt.retryCount }}</td>
          <td>{{ attempt.errorCode || '—' }}</td>
          <td>{{ attempt.queuedAt || '—' }} / {{ attempt.finishedAt || '—' }}</td>
          <td>{{ attempt.workerId || '—' }}</td>
          <td>{{ attempt.sourceMode || '—' }}</td>
        </tr>
      </tbody>
    </table>
  </div>
</template>
