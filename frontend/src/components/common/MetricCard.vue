<script setup>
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
