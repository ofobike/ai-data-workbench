export function formatRate(value) {
  if (value === null || value === undefined) return '—'
  const num = Number(value)
  if (Number.isNaN(num)) return '—'
  return `${(num * 100).toFixed(1)}%`
}

export function formatRateLong(value) {
  if (value === null || value === undefined) return '—'
  const num = Number(value)
  if (Number.isNaN(num)) return '—'
  return `${(num * 100).toFixed(2)}%`
}

export function formatJson(value) {
  if (value === null || value === undefined) return '—'
  return JSON.stringify(value, null, 2)
}

export function compactDetails(details) {
  if (!details || typeof details !== 'object') return '—'
  return Object.entries(details)
    .map(([key, value]) => `${key}: ${typeof value === 'object' ? JSON.stringify(value) : value}`)
    .join('；')
}
