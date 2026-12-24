<script setup>
// 纯展示指标卡：总览和巡检共用，不承载业务判断，所有数值由父组件算好后传入。
defineProps({
  label: { type: String, required: true },
  value: { type: [String, Number], default: '—' },
  hint: { type: String, default: '' },
})
</script>

<template>
  <div class="metric">
    <span>{{ label }}</span>
    <strong>{{ value }}</strong>
    <span v-if="hint" class="muted">{{ hint }}</span>
  </div>
</template>
