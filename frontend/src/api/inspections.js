import { request } from './client'

/**
 * 运行巡检。asOf 可传 ISO 本地时间，用于复现 T+2 截止时间前后的超时判定；
 * 不传时由后端使用当前时间。
 */
export function runInspection(asOf) {
  return request('/api/inspections', { method: 'POST', params: { asOf } })
}

/** 获取最近一次巡检批次及异常明细；尚未巡检时后端返回 404。 */
export function getLatestInspection() {
  return request('/api/inspections/latest')
}
