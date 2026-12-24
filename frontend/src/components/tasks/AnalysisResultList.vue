<script setup>
// 展示全部分析版本：superseded 仅表示旧版本，不会从历史中删除；
// 证据/引用校验标签用于直接看到该版本是否满足可追溯性约束。
defineProps({
  results: { type: Array, default: () => [] },
})
</script>

<template>
  <div class="card">
    <h3>结构化分析结果</h3>
    <div v-if="!results.length" class="muted">暂无分析结果。</div>
    <div v-for="item in results" :key="item.resultId" class="card">
      <div class="row-gap" style="justify-content: space-between;">
        <strong>
          版本 v{{ item.resultVersion }}
          <span v-if="item.superseded" class="tag warn">旧版本（已被取代）</span>
          <span v-else class="tag ok">当前最新</span>
          <span class="tag">{{ item.modelMode }}</span>
          <span class="tag">{{ item.modelName || '—' }}</span>
        </strong>
        <span class="muted">{{ item.analyzedAt || '—' }}</span>
      </div>
      <dl class="kv">
        <dt>摘要</dt>
        <dd>{{ item.summary || '—' }}</dd>
        <dt>提及 / 推荐 / 情感</dt>
        <dd>{{ item.brandMentioned }} / {{ item.recommended }} / {{ item.sentiment || '—' }}</dd>
        <dt>证据原文</dt>
        <dd>{{ item.evidenceText || '—' }}</dd>
        <dt>引用链接</dt>
        <dd>
          <template v-if="item.citationUrls?.length">
            <div v-for="url in item.citationUrls" :key="url">
              <a :href="url" target="_blank" rel="noopener noreferrer">{{ url }}</a>
            </div>
          </template>
          <span v-else class="muted">无</span>
        </dd>
        <dt>风险标记</dt>
        <dd>
          <template v-if="item.riskFlags?.length">
            <span v-for="flag in item.riskFlags" :key="flag" class="tag warn">{{ flag }}</span>
          </template>
          <span v-else class="muted">无</span>
        </dd>
        <dt>校验</dt>
        <dd>
          <span :class="['tag', item.evidenceValid ? 'ok' : 'bad']">证据：{{ item.evidenceValid }}</span>
          <span :class="['tag', item.citationValid ? 'ok' : 'bad']">引用：{{ item.citationValid }}</span>
          <span v-if="item.validationIssues?.length" class="error">{{ item.validationIssues.join(', ') }}</span>
        </dd>
      </dl>
    </div>
  </div>
</template>
