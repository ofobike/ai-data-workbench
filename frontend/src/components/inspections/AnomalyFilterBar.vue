<script setup>
import { ANOMALY_OPTIONS } from '@/constants/labels'

defineProps({
  status: { type: String, default: 'OPEN' },
  anomalyType: { type: String, default: '' },
  keyword: { type: String, default: '' },
})

const emit = defineEmits(['update:status', 'update:anomalyType', 'update:keyword'])
</script>

<template>
  <div class="filters" style="margin-bottom: 8px;">
    <label>
      状态
      <select :value="status" @change="emit('update:status', $event.target.value)">
        <option value="OPEN">OPEN 未解决</option>
        <option value="ALL">全部</option>
        <option value="RESOLVED">RESOLVED 已解决</option>
        <option value="SUPERSEDED">SUPERSEDED 已被取代</option>
      </select>
    </label>
    <label>
      异常类型
      <select :value="anomalyType" @change="emit('update:anomalyType', $event.target.value)">
        <option value="">全部类型</option>
        <option v-for="item in ANOMALY_OPTIONS" :key="item.value" :value="item.value">
          {{ item.label }} ({{ item.value }})
        </option>
      </select>
    </label>
    <label>
      关键字
      <input :value="keyword" placeholder="taskKey / anomalyId / details" @input="emit('update:keyword', $event.target.value)" />
    </label>
  </div>
</template>
