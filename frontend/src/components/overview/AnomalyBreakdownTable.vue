<script setup>
// 只展示总览接口返回的 OPEN 异常类型分布；完整明细和恢复入口在巡检页。
defineProps({
  rows: { type: Array, default: () => [] },
})
</script>

<template>
  <div class="card">
    <h3>当前 OPEN 异常按类型统计</h3>
    <div v-if="!rows.length" class="muted">当前筛选范围没有 OPEN 异常</div>
    <table v-else>
      <thead>
        <tr>
          <th>异常类型</th>
          <th>数量</th>
        </tr>
      </thead>
      <tbody>
        <tr v-for="row in rows" :key="row.key">
          <td>{{ row.label }} <span class="muted">({{ row.key }})</span></td>
          <td>{{ row.count }}</td>
        </tr>
      </tbody>
    </table>
  </div>
</template>
