import { request } from './client'

export function getHealth() {
  return request('/api/health')
}

export function importSeed() {
  return request('/api/admin/import-seed', { method: 'POST' })
}
