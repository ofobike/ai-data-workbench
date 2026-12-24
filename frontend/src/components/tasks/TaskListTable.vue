<script setup>
import { RouterLink } from 'vue-router'
import { anomalyLabel, attemptStateLabel } from '@/constants/labels'

// 列表为纯展示组件；result 自带 page/size/total/totalPages，分页只上抛目标页码。
// 父组件负责更新 filters.page 并重新请求 /api/tasks。
defineProps({
  result: { type: Object, default: null },
  loading: { type: Boolean, default: false },
})

const emit = defineEmits(['change-page'])
</script>

<template>
  <section class="card">
    <div class="row-gap" style="justify-content: space-between; margin-bottom: 8px;">
      <div>
        <strong>任务列表</strong>
        <span v-if="result" class="muted">共 {{ result.total }} 条，第 {{ result.page }} / {{ result.totalPages || 1 }} 页</span>
        <span v-if="loading" class="muted">加载中...</span>
      </div>
      <span class="muted">业务键格式：asset_id|platform|business_date</span>
    </div>

    <div v-if="result && result.items?.length">
      <table>
        <thead>
          <tr>
            <th>任务键 taskKey</th>
            <th>品牌 / 产品</th>
            <th>平台</th>
            <th>日期</th>
            <th>提问</th>
            <th>最新状态</th>
            <th>尝试</th>
            <th>失败原因</th>
            <th>有效完成</th>
            <th>提及</th>
            <th>OPEN 异常</th>
            <th></th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="row in result.items" :key="row.taskKey">
            <td>
              <RouterLink :to="{ path: '/task', query: { taskKey: row.taskKey } }">{{ row.taskKey }}</RouterLink>
            </td>
            <td>{{ row.brandName || row.brandId }} / {{ row.assetName || row.assetId }}</td>
            <td>{{ row.platform }}</td>
            <td>{{ row.businessDate }}</td>
            <td>{{ row.question }}</td>
            <td>
              {{ attemptStateLabel(row.latestAttemptState) }}
              <span v-if="row.latestAttemptNo" class="muted">#{{ row.latestAttemptNo }}</span>
            </td>
            <td>{{ row.attemptCount }}</td>
            <td>{{ row.latestErrorCode || '—' }}</td>
            <td>
              <span :class="['tag', row.validCompleted ? 'ok' : 'bad']">
                {{ row.validCompleted ? '有效完成' : '未完成' }}
              </span>
            </td>
            <td>{{ row.mentioned ? '是' : '否' }}</td>
            <td>
              <template v-if="row.anomalies?.length">
                <span v-for="code in row.anomalies" :key="code" class="tag warn">{{ anomalyLabel(code) }}</span>
              </template>
              <span v-else class="muted">—</span>
            </td>
            <td>
              <RouterLink :to="{ path: '/task', query: { taskKey: row.taskKey } }">详情</RouterLink>
            </td>
          </tr>
        </tbody>
      </table>

      <div class="pagination">
        <button :disabled="loading || result.page <= 1" @click="emit('change-page', result.page - 1)">上一页</button>
        <span>第 {{ result.page }} / {{ result.totalPages || 1 }} 页</span>
        <button
          :disabled="loading || result.page >= (result.totalPages || 1)"
          @click="emit('change-page', result.page + 1)"
        >
          下一页
        </button>
      </div>
    </div>

    <div v-else-if="result" class="muted">没有符合条件的任务。</div>
    <div v-else-if="!loading" class="muted">暂无任务数据，请点击右上角加载测试数据。</div>
  </section>
</template>
