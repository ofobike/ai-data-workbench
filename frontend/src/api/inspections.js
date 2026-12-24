import { request } from './client'

export function runInspection(asOf) {
  return request('/api/inspections', { method: 'POST', params: { asOf } })
}

export function getLatestInspection() {
  return request('/api/inspections/latest')
}
