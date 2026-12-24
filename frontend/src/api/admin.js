import { request } from './client'

/** 健康检查：返回当前 profile、Mock/Live 模式以及数据库是否已加载数据。 */
export function getHealth() {
  return request('/api/health')
}

/** 幂等导入 seed_all.json；重复调用会重置业务表，而不是追加重复数据。 */
export function importSeed() {
  return request('/api/admin/import-seed', { method: 'POST' })
}
