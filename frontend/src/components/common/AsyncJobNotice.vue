<script setup>
import { jobStatusLabel } from '@/constants/labels'

// 统一展示当前异步任务的状态和错误信息；job 为 null 时不渲染，避免页面出现空提示框。
defineProps({
  job: { type: Object, default: null },
  title: { type: String, default: '当前异步任务' },
})
</script>

<template>
  <div v-if="job" class="notice">
    {{ title }}：{{ job.jobId }}，
    状态：<strong>{{ jobStatusLabel(job.status) }}</strong>
    <span v-if="job.mode" class="tag">{{ job.mode }}</span>
    <span v-if="job.errorMessage" class="error"> {{ job.errorMessage }}</span>
  </div>
</template>
