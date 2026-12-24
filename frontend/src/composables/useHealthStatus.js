import { onMounted, ref } from 'vue'
import { getHealth, importSeed as importSeedApi } from '@/api/admin'

/**
 * 顶部健康状态与种子导入逻辑，避免 App.vue 同时承担请求和展示。
 */
export function useHealthStatus({ onImported } = {}) {
  const health = ref(null)
  const healthError = ref('')
  const importing = ref(false)
  const importResult = ref(null)
  const importError = ref('')

  async function loadHealth() {
    try {
      health.value = await getHealth()
      healthError.value = ''
    } catch (err) {
      health.value = null
      healthError.value = err.message
    }
  }

  async function importSeed() {
    if (importing.value) return
    importing.value = true
    importError.value = ''
    try {
      importResult.value = await importSeedApi()
      onImported?.()
      await loadHealth()
    } catch (err) {
      importResult.value = null
      importError.value = err.message
    } finally {
      importing.value = false
    }
  }

  onMounted(loadHealth)

  return {
    health,
    healthError,
    importing,
    importResult,
    importError,
    loadHealth,
    importSeed,
  }
}
