<script setup>
import DomainFilters from '@/components/filters/DomainFilters.vue'
import { ANOMALY_OPTIONS, LATEST_STATE_OPTIONS } from '@/constants/labels'

const props = defineProps({
  modelValue: { type: Object, required: true },
  dimensions: { type: Object, default: () => ({ brands: [], assets: [], platforms: [], dates: [] }) },
  loading: { type: Boolean, default: false },
})

const emit = defineEmits(['update:modelValue', 'search', 'reset'])

function updateField(key, value) {
  emit('update:modelValue', { ...props.modelValue, [key]: value })
}
</script>

<template>
  <section class="card">
    <form class="filters" @submit.prevent="emit('search')">
      <DomainFilters
        :model-value="modelValue"
        :dimensions="dimensions"
        @update:modelValue="emit('update:modelValue', $event)"
      />

      <label>
        有效完成
        <select :value="modelValue.valid" @change="updateField('valid', $event.target.value)">
          <option value="">全部</option>
          <option value="true">是</option>
          <option value="false">否</option>
        </select>
      </label>

      <label>
        最新执行状态
        <select :value="modelValue.latestState" @change="updateField('latestState', $event.target.value)">
          <option value="">全部</option>
          <option v-for="item in LATEST_STATE_OPTIONS" :key="item.value" :value="item.value">
            {{ item.label }}
          </option>
        </select>
      </label>

      <label>
        异常类型
        <select :value="modelValue.anomalyType" @change="updateField('anomalyType', $event.target.value)">
          <option value="">全部</option>
          <option v-for="item in ANOMALY_OPTIONS" :key="item.value" :value="item.value">
            {{ item.label }} ({{ item.value }})
          </option>
        </select>
      </label>

      <label>
        关键字
        <input
          :value="modelValue.q"
          placeholder="taskKey / 资产 / 提问"
          @input="updateField('q', $event.target.value)"
          @keyup.enter="emit('search')"
        />
      </label>

      <button type="submit" :disabled="loading">查询</button>
      <button type="button" :disabled="loading" @click="emit('reset')">重置</button>
    </form>
  </section>
</template>
