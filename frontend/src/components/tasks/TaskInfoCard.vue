<script setup>
import { anomalyLabel } from '@/constants/labels'

// 展示任务定义、资产/意图、执行计数与当前 OPEN 异常；完整历史在下方独立卡片中。
defineProps({
  detail: { type: Object, required: true },
})
</script>

<template>
  <div class="card">
    <h3>任务信息</h3>
    <dl class="kv">
      <dt>taskKey</dt>
      <dd>{{ detail.expectedTask.taskKey }}</dd>
      <dt>提问</dt>
      <dd>{{ detail.expectedTask.question }}</dd>
      <dt>资产</dt>
      <dd>{{ detail.asset?.assetName || detail.expectedTask.assetId }}（{{ detail.expectedTask.assetId }}）</dd>
      <dt>品牌</dt>
      <dd>{{ detail.asset?.brandName || detail.expectedTask.brandId }}</dd>
      <dt>平台 / 日期</dt>
      <dd>{{ detail.expectedTask.platform }} / {{ detail.expectedTask.businessDate }}</dd>
      <dt>交付时限</dt>
      <dd>{{ detail.expectedTask.analysisDueAt || '—' }}（priority：{{ detail.expectedTask.priority || '—' }}）</dd>
      <dt>意图</dt>
      <dd>{{ detail.intent?.intentType || detail.expectedTask.intentId }} / {{ detail.intent?.scenario || '—' }}</dd>
      <dt>执行历史</dt>
      <dd>尝试 {{ detail.attemptCount }} 次，采集 {{ detail.captureCount }} 条，分析 {{ detail.analysisCount }} 个版本</dd>
      <dt>当前异常</dt>
      <dd>
        <template v-if="detail.anomalies?.length">
          <span v-for="code in detail.anomalies" :key="code" class="tag warn">{{ anomalyLabel(code) }}</span>
        </template>
        <span v-else class="muted">无 OPEN 异常</span>
      </dd>
    </dl>
  </div>
</template>
