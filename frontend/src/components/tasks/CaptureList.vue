<script setup>
// 每个 capture 展示可追溯的原始回答与来源；重新解析只上抛事件，
// busyAction 由父页面统一维护，保证同一时间只允许一个解析/恢复动作。
defineProps({
  captures: { type: Array, default: () => [] },
  busyAction: { type: String, default: '' },
})

const emit = defineEmits(['reanalyze'])
</script>

<template>
  <div class="card">
    <h3>原始回答与重新解析</h3>
    <div v-if="!captures.length" class="muted">暂无采集记录。</div>
    <div v-for="capture in captures" :key="capture.captureId" class="card">
      <div class="row-gap" style="justify-content: space-between;">
        <strong>{{ capture.captureId }}</strong>
        <span class="muted">
          {{ capture.capturedAt || '—' }} / {{ capture.sourceKind || '—' }} /
          payloadValid={{ capture.payloadValid }}
        </span>
      </div>
      <div>
        来源：
        <a v-if="capture.sourceUrl" :href="capture.sourceUrl" target="_blank" rel="noopener noreferrer">
          {{ capture.sourceUrl }}
        </a>
        <span v-else class="muted">—</span>
      </div>
      <pre>{{ capture.rawAnswer }}</pre>
      <button :disabled="!!busyAction" @click="emit('reanalyze', capture)">
        {{ busyAction === `reanalyze-${capture.captureId}` ? '解析中...' : '重新解析' }}
      </button>
    </div>
  </div>
</template>
