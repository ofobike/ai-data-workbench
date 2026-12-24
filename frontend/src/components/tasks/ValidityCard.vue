<script setup>
// 四个有效性标签对应后端 TaskFactService/EvidenceValidator 的统一口径，
// 这里只展示结果和 issues，避免前端重新推导“有效完成”规则。
defineProps({
  validity: { type: Object, required: true },
})
</script>

<template>
  <div class="card">
    <h3>有效性校验</h3>
    <div class="row-gap">
      <span :class="['tag', validity.validResult ? 'ok' : 'bad']">
        {{ validity.validResult ? '有效完成' : '未有效完成' }}
      </span>
      <span :class="['tag', validity.captureValid ? 'ok' : 'bad']">采集有效：{{ validity.captureValid }}</span>
      <span :class="['tag', validity.evidenceValid ? 'ok' : 'bad']">证据有效：{{ validity.evidenceValid }}</span>
      <span :class="['tag', validity.citationValid ? 'ok' : 'bad']">引用有效：{{ validity.citationValid }}</span>
    </div>
    <ul v-if="validity.issues?.length">
      <li v-for="issue in validity.issues" :key="issue" class="error">{{ issue }}</li>
    </ul>
  </div>
</template>
