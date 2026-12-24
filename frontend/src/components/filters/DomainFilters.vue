<script setup>
import { computed } from 'vue'

const props = defineProps({
  dimensions: { type: Object, default: () => ({ brands: [], assets: [], platforms: [], dates: [] }) },
  modelValue: { type: Object, required: true },
})

const emit = defineEmits(['update:modelValue'])

// assets 同时包含品牌和产品，产品筛选只展示非 brand 类型。
const productAssets = computed(() =>
  (props.dimensions.assets || []).filter((asset) => asset.assetType !== 'brand'),
)

// 品牌变化时按 brandId 收敛产品选项；品牌筛选为空时展示全部产品。
const filteredAssets = computed(() => {
  const brandId = props.modelValue.brandId
  return productAssets.value.filter((asset) => !brandId || asset.brandId === brandId)
})

// 不直接修改 props：每次变化 emit 一个新对象，父组件通过 v-model 持有筛选状态。
// 切换品牌后如果当前选中的产品不属于新品牌，自动清空 assetId，避免提交非法组合。
function updateField(key, value) {
  const next = { ...props.modelValue, [key]: value }
  if (key === 'brandId' && next.assetId) {
    const valid = productAssets.value.some(
      (asset) => asset.assetId === next.assetId && (!value || asset.brandId === value),
    )
    if (!valid) next.assetId = ''
  }
  emit('update:modelValue', next)
}
</script>

<template>
  <label>
    品牌
    <select :value="modelValue.brandId" @change="updateField('brandId', $event.target.value)">
      <option value="">全部品牌</option>
      <option v-for="brand in dimensions.brands" :key="brand.brandId" :value="brand.brandId">
        {{ brand.brandName }}
      </option>
    </select>
  </label>

  <label>
    产品
    <select :value="modelValue.assetId" @change="updateField('assetId', $event.target.value)">
      <option value="">全部产品</option>
      <option v-for="asset in filteredAssets" :key="asset.assetId" :value="asset.assetId">
        {{ asset.assetName }}
      </option>
    </select>
  </label>

  <label>
    平台
    <select :value="modelValue.platform" @change="updateField('platform', $event.target.value)">
      <option value="">全部平台</option>
      <option v-for="platform in dimensions.platforms" :key="platform" :value="platform">
        {{ platform }}
      </option>
    </select>
  </label>

  <label>
    监测日期
    <select :value="modelValue.date" @change="updateField('date', $event.target.value)">
      <option value="">全部日期</option>
      <option v-for="date in dimensions.dates" :key="date" :value="date">
        {{ date }}
      </option>
    </select>
  </label>
</template>
