import axios from 'axios'

/** 为某个后端基址创建 axios 实例，统一错误处理 */
export function createApi(baseURL: string) {
  const instance = axios.create({
    baseURL,
    timeout: 120000 // 模型调用可能较慢
  })
  instance.interceptors.response.use(
    response => response,
    error => {
      const msg = error.response?.data?.message || error.message || '请求失败'
      return Promise.reject(new Error(msg))
    }
  )
  return instance
}

/** SSE 流式请求：用 fetch 读取 ReadableStream，逐块回调；返回中止函数 */
export async function streamGet(
  url: string,
  params: Record<string, string>,
  onChunk: (text: string) => void,
  signal?: AbortSignal
): Promise<void> {
  const query = new URLSearchParams(params).toString()
  const response = await fetch(`${url}?${query}`, { signal })
  if (!response.ok || !response.body) {
    throw new Error(`流式请求失败：HTTP ${response.status}`)
  }
  const reader = response.body.getReader()
  const decoder = new TextDecoder('utf-8')
  let buffer = ''
  while (true) {
    const { done, value } = await reader.read()
    if (done) break
    buffer += decoder.decode(value, { stream: true })
    // SSE 以空行分隔事件，逐条解析 data: 行
    const events = buffer.split('\n\n')
    buffer = events.pop() || ''
    for (const event of events) {
      for (const line of event.split('\n')) {
        if (line.startsWith('data:')) {
          onChunk(line.slice(5).trimStart())
        }
      }
    }
  }
  if (buffer.trim()) {
    for (const line of buffer.split('\n')) {
      if (line.startsWith('data:')) onChunk(line.slice(5).trimStart())
    }
  }
}
