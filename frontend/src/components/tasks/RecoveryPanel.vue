<script setup>
import { formatJson } from '@/utils/format'

// 恢复必须存在 recovery_fixture，没有离线补采输入的任务直接禁用按钮。
// incomingAnomalyId 来自巡检页跳转，用于把恢复动作和具体异常关联起来。
defineProps({
  incomingAnomalyId: { type: String, default: '' },
  recoveryFixture: { type: Object, default: null },
  recoveryActions: { type: Array, default: () => [] },
  busyAction: { type: String, default: '' },
})

const emit = defineEmits(['recover'])
</script>

<template>
  <div class="card">
    <h3>离线补采 / 恢复</h3>
    <p v-if="incomingAnomalyId" class="muted">来自巡检的 anomalyId：{{ incomingAnomalyId }}</p>
    <p v-if="recoveryFixture?.available">
      可用补采输入：mode={{ recoveryFixture.recoveryMode }}，
      期望提及={{ recoveryFixture.expectedMentioned }}，
      notes={{ recoveryFixture.notes || '—' }}
    </p>
    <p v-else class="muted">该任务没有 recovery_fixture，无法执行离线补采。</p>
    <button :disabled="!!busyAction || !recoveryFixture?.available" @click="emit('recover')">
      {{ busyAction === 'recover' ? '恢复中...' : '执行补采 / 恢复' }}
    </button>

    <h4>恢复动作记录</h4>
    <div v-if="!recoveryActions.length" class="muted">暂无恢复动作。</div>
    <div v-for="action in recoveryActions" :key="action.actionId" class="card">
      <div>
        <strong>{{ action.actionId }}</strong>
        <span class="tag">{{ action.status }}</span>
        <span class="muted">{{ action.actionType }} / {{ action.createdAt || '—' }}</span>
      </div>
      <div class="muted">jobId={{ action.jobId }} anomalyId={{ action.anomalyId || '—' }}</div>
      <div>{{ action.message || '—' }}</div>
      <details>
        <summary>beforeState</summary>
        <pre>{{ formatJson(action.beforeState) }}</pre>
      </details>
      <details>
        <summary>afterState</summary>
        <pre>{{ formatJson(action.afterState) }}</pre>
      </details>
    </div>
  </div>
</template>
