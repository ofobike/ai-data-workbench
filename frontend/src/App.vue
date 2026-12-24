<script setup>
import { provide, ref } from 'vue'
import { RouterView } from 'vue-router'
import AppHeader from '@/components/layout/AppHeader.vue'
import SeedImportBanner from '@/components/layout/SeedImportBanner.vue'
import { useHealthStatus } from '@/composables/useHealthStatus'

const refreshVersion = ref(0)
provide('refreshVersion', refreshVersion)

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
