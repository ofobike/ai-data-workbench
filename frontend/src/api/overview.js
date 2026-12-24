import { request } from './client'

export function getDimensions() {
  return request('/api/meta/dimensions')
}

export function getOverview(params) {
  return request('/api/overview', { params })
}
