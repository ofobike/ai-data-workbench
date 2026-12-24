<script setup>
import DomainFilters from '@/components/filters/DomainFilters.vue'
import { ANOMALY_OPTIONS, LATEST_STATE_OPTIONS } from '@/constants/labels'

// 表单不持有筛选真值：所有输入变化通过 update:modelValue 回传父组件。
// 这样父组件可以在同一对象里维护 page/size，并统一决定何时按 Enter/查询触发请求。
const props = defineProps({
  modelValue: { type: Object, required: true },
  dimensions: { type: Object, default: () => ({ brands: [], assets: [], platforms: [], dates: [] }) },
  loading: { type: Boolean, default: false },
})

const emit = defineEmits(['update:modelValue', 'search', 'reset'])

// 更新单个字段时复制整个对象，避免直接修改父组件传入的 props 引用。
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
