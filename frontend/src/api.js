const API_BASE = (import.meta.env.VITE_API_BASE || '').replace(/\/$/, '')

function buildQuery(params = {}) {
  const search = new URLSearchParams()
  for (const [key, value] of Object.entries(params)) {
    if (value === undefined || value === null || value === '') continue
    search.append(key, String(value))
  }
  const query = search.toString()
  return query ? `?${query}` : ''
}

async function request(path, options = {}) {
  const { method = 'GET', params, body, headers = {} } = options
  const requestHeaders = { ...headers }
  if (body !== undefined) requestHeaders['Content-Type'] = 'application/json'

  let response
  try {
    response = await fetch(`${API_BASE}${path}${buildQuery(params)}`, {
      method,
      headers: requestHeaders,
      body: body === undefined ? undefined : JSON.stringify(body),
    })
  } catch (err) {
    throw new Error(`无法连接后端：${err.message}`)
  }

  const text = await response.text()
  let payload = null
  if (text) {
    try {
      payload = JSON.parse(text)
    } catch {
      payload = null
    }
  }

  if (!response.ok || (payload && payload.code !== undefined && payload.code !== 0)) {
    const message = payload?.message || `请求失败（HTTP ${response.status}）`
    const trace = payload?.traceId ? `（traceId: ${payload.traceId}）` : ''
    const error = new Error(`${message}${trace}`)
    error.status = response.status
    error.code = payload?.code
    error.traceId = payload?.traceId
    throw error
  }

  return payload && Object.prototype.hasOwnProperty.call(payload, 'data') ? payload.data : payload
}

export const api = {
  health: () => request('/api/health'),
  importSeed: () => request('/api/admin/import-seed', { method: 'POST' }),
  dimensions: () => request('/api/meta/dimensions'),
  overview: (params) => request('/api/overview', { params }),
  tasks: (params) => request('/api/tasks', { params }),
  taskDetail: (taskKey) => request(`/api/tasks/${encodeURIComponent(taskKey)}`),
  reanalyze: (captureId, idempotencyKey) =>
    request(`/api/captures/${encodeURIComponent(captureId)}/reanalyze`, {
      method: 'POST',
      headers: idempotencyKey ? { 'Idempotency-Key': idempotencyKey } : {},
    }),
  job: (jobId) => request(`/api/jobs/${encodeURIComponent(jobId)}`),
  runInspection: (asOf) => request('/api/inspections', { method: 'POST', params: { asOf } }),
  latestInspection: () => request('/api/inspections/latest'),
  recover: (taskKey, { anomalyId, idempotencyKey } = {}) =>
    request(`/api/tasks/${encodeURIComponent(taskKey)}/recover`, {
      method: 'POST',
      params: { anomalyId },
      headers: idempotencyKey ? { 'Idempotency-Key': idempotencyKey } : {},
    }),
  recoveryAction: (actionId) => request(`/api/recovery-actions/${encodeURIComponent(actionId)}`),
}
