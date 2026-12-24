import { request } from './client'

export function getTasks(params) {
  return request('/api/tasks', { params })
}

export function getTaskDetail(taskKey) {
  return request(`/api/tasks/${encodeURIComponent(taskKey)}`)
}
