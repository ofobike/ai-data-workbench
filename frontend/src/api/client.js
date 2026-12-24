/**
 * 统一 REST 请求客户端。
 * 默认 API_BASE 为空：开发环境由 Vite 代理 /api，Docker 部署由 Nginx 代理 /api 到后端；
 * 只有直连后端地址时才需要设置 VITE_API_BASE。
 */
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

  // 后端统一返回 { code, message, data, traceId }；HTTP 状态码和业务 code 都要检查。
  // 把 status/code/traceId 带到 Error 上，页面可以区分 404 空状态、409 冲突和一般错误。
  if (!response.ok || (payload && payload.code !== undefined && payload.code !== 0)) {
    const message = payload?.message || `请求失败（HTTP ${response.status}）`
    const trace = payload?.traceId ? `（traceId: ${payload.traceId}）` : ''
    const error = new Error(`${message}${trace}`)
    error.status = response.status
    error.code = payload?.code
    error.traceId = payload?.traceId
    throw error
  }

  // 成功响应统一解包 data，组件层只接触业务 DTO；无 data 字段时保留原响应。
  return payload && Object.prototype.hasOwnProperty.call(payload, 'data') ? payload.data : payload
}
