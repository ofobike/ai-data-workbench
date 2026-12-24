<script setup>
// asOf 是可选的历史基准时间，用于验证 T+2 截止时间前后 running/queued 是否判为超时；
// 留空交给后端使用当前时间。运行和刷新请求由父页面发起，本组件只上抛事件。
defineProps({
  asOf: { type: String, default: '' },
  loading: { type: Boolean, default: false },
  running: { type: Boolean, default: false },
})

const emit = defineEmits(['update:asOf', 'run', 'refresh'])
</script>

<template>
  <section class="card">
    <div class="filters">
      <label>
        可选 asOf（ISO 本地时间）
        <input
          :value="asOf"
          placeholder="例如 2026-10-13T12:00（留空为当前时间）"
          size="34"
          @input="emit('update:asOf', $event.target.value)"
        />
      </label>
      <button :disabled="running" @click="emit('run')">{{ running ? '巡检中...' : '运行巡检' }}</button>
      <button :disabled="loading" @click="emit('refresh')">刷新最近结果</button>
      <span v-if="loading || running" class="muted">加载中...</span>
    </div>
  </section>
</template>
