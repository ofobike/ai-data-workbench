/** 百分比格式化：后端返回 0~1 的小数，空值/非法值统一显示占位符。 */
export function formatRate(value) {
  if (value === null || value === undefined) return '—'
  const num = Number(value)
  if (Number.isNaN(num)) return '—'
  return `${(num * 100).toFixed(1)}%`
}

/** 保留两位小数，用于需要更精确展示的报告/日志类场景。 */
export function formatRateLong(value) {
  if (value === null || value === undefined) return '—'
  const num = Number(value)
  if (Number.isNaN(num)) return '—'
  return `${(num * 100).toFixed(2)}%`
}

/** 调试/审计 JSON 展示：保持缩进，空值显示占位符而不是 "undefined"。 */
export function formatJson(value) {
  if (value === null || value === undefined) return '—'
  return JSON.stringify(value, null, 2)
}

/** 把异常 details 对象压成一行用于表格摘要，完整 JSON 仍由页面 details 展开查看。 */
export function compactDetails(details) {
  if (!details || typeof details !== 'object') return '—'
  return Object.entries(details)
    .map(([key, value]) => `${key}: ${typeof value === 'object' ? JSON.stringify(value) : value}`)
    .join('；')
}
