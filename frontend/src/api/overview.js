import { request } from './client'

/** 获取品牌/产品、平台、日期筛选项，用于前端级联筛选。 */
export function getDimensions() {
  return request('/api/meta/dimensions')
}

/** 按当前筛选条件获取总览指标与平台/品牌/日期对比数据。 */
export function getOverview(params) {
  return request('/api/overview', { params })
}
