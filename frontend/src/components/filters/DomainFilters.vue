<script setup>
import { computed } from 'vue'

const props = defineProps({
  dimensions: { type: Object, default: () => ({ brands: [], assets: [], platforms: [], dates: [] }) },
  modelValue: { type: Object, required: true },
})

const emit = defineEmits(['update:modelValue'])

const productAssets = computed(() =>
  (props.dimensions.assets || []).filter((asset) => asset.assetType !== 'brand'),
)

const filteredAssets = computed(() => {
  const brandId = props.modelValue.brandId
  return productAssets.value.filter((asset) => !brandId || asset.brandId === brandId)
})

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
