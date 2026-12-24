<script setup>
import { jobStatusLabel } from '@/constants/labels'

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
