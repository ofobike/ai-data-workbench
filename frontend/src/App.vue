<script setup>
import { provide, ref } from 'vue'
import { RouterView } from 'vue-router'
import AppHeader from '@/components/layout/AppHeader.vue'
import SeedImportBanner from '@/components/layout/SeedImportBanner.vue'
import { useHealthStatus } from '@/composables/useHealthStatus'

// 导入 seed 会重置业务表，用版本号通知所有页面重新拉取数据。
// 这里通过 provide/inject 传递，避免每个页面各自监听导入状态。
const refreshVersion = ref(0)
provide('refreshVersion', refreshVersion)

// Header 只负责展示和触发事件，健康检查与导入请求都收口在 composable 中。
const { health, healthError, importing, importResult, importError, loadHealth, importSeed } =
  useHealthStatus({
    onImported: () => {
      refreshVersion.value += 1
    },
  })
</script>

<template>
  <AppHeader
    :health="health"
    :health-error="healthError"
    :importing="importing"
    @import-seed="importSeed"
    @refresh="loadHealth"
  />

  <SeedImportBanner :error="importError" :result="importResult" />

  <main class="page">
    <RouterView />
  </main>
</template>
