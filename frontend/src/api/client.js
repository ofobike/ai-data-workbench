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

/**
 * 统一请求封装：拼接 API_BASE、查询参数、JSON body，并识别后端 ApiResponse。
 * 非 2xx 或 code !== 0 时抛出带 status/code/traceId 的 Error，供页面统一展示。
 */
export async function request(path, options = {}) {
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
