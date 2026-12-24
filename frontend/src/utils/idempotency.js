/**
 * 生成客户端幂等键。前缀区分 reparse/recover，便于在日志和后端 request_id 中定位；
 * 优先使用 crypto.randomUUID，旧环境回退到时间戳+随机数。
 */
export function newIdempotencyKey(prefix) {
  const uuid = globalThis.crypto?.randomUUID?.() || `${Date.now()}-${Math.random().toString(16).slice(2)}`
  return `${prefix}-${uuid}`
}
