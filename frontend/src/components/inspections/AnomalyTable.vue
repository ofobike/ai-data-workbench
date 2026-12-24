<script setup>
import { RouterLink } from 'vue-router'
import { anomalyLabel, anomalyStatusLabel } from '@/constants/labels'
import { compactDetails, formatJson } from '@/utils/format'

// 只有带 taskKey 且状态为 OPEN 的任务级异常提供“补采 / 恢复”入口；
// 聚合快照级异常 taskKey 为空（检查 metric_snapshots），没有单任务恢复动作。
defineProps({
  items: { type: Array, default: () => [] },
  busyAction: { type: String, default: '' },
})

const emit = defineEmits(['recover'])
</script>

<template>
  <div>
    <div v-if="!items.length" class="muted">当前筛选条件下没有异常。</div>
    <table v-else>
      <thead>
        <tr>
          <th>anomalyId</th>
          <th>异常类型</th>
          <th>严重级别</th>
          <th>状态</th>
          <th>taskKey</th>
          <th>详情</th>
          <th>检测 / 解决</th>
          <th>操作</th>
        </tr>
      </thead>
      <tbody>
        <tr v-for="item in items" :key="item.anomalyId">
          <td>{{ item.anomalyId }}</td>
          <td>
            {{ anomalyLabel(item.anomalyType) }}
            <span class="muted">({{ item.anomalyType }})</span>
          </td>
          <td><span class="tag">{{ item.severity }}</span></td>
          <td>
            <span :class="['tag', item.status === 'OPEN' ? 'bad' : item.status === 'RESOLVED' ? 'ok' : 'warn']">
              {{ anomalyStatusLabel(item.status) }}
            </span>
          </td>
          <td>
            <template v-if="item.taskKey">
              <RouterLink :to="{ path: '/task', query: { taskKey: item.taskKey, anomalyId: item.anomalyId } }">
                {{ item.taskKey }}
              </RouterLink>
            </template>
            <span v-else class="muted">聚合快照级</span>
          </td>
          <td>
            <div>{{ compactDetails(item.details) }}</div>
            <!-- 表格摘要太长时，details 展开完整结构化证据（如 attempt/result/snapshot 差值） -->
            <details>
                <summary>JSON</summary>
                <pre>{{ formatJson(item.details) }}</pre>
              </details>
          </td>
          <td>
            {{ item.detectedAt || '—' }}
            <div class="muted">resolved: {{ item.resolvedAt || '—' }}（{{ item.resolvedBy || '—' }}）</div>
          </td>
          <td>
            <div class="row-gap">
              <RouterLink
                v-if="item.taskKey"
                :to="{ path: '/task', query: { taskKey: item.taskKey, anomalyId: item.anomalyId } }"
              >
                详情
              </RouterLink>
              <button
                v-if="item.taskKey && item.status === 'OPEN'"
                :disabled="!!busyAction"
                @click="emit('recover', item)"
              >
                {{ busyAction === item.anomalyId ? '恢复中...' : '补采 / 恢复' }}
              </button>
              <span v-else-if="!item.taskKey" class="muted">无单任务恢复</span>
            </div>
          </td>
        </tr>
      </tbody>
    </table>
  </div>
</template>
