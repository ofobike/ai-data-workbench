import { request } from './client'

/** 分页查询任务列表，params 包含维度、状态、异常类型和关键字筛选。 */
export function getTasks(params) {
  return request('/api/tasks', { params })
}

/** 查询单个任务详情；taskKey 中的 "|" 必须编码后再放入路径。 */
export function getTaskDetail(taskKey) {
  return request(`/api/tasks/${encodeURIComponent(taskKey)}`)
}
