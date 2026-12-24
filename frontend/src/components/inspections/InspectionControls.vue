<script setup>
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
