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

/** 命名事件回调：chunk 走 onChunk，其余事件（如 trace）走 onEvent */
export interface SseHandlers {
  onChunk?: (text: string) => void
  onEvent?: (event: string, data: string) => void
}

/**
 * 读取带 event 名的 SSE（Spring SseEmitter）。
 * 与 streamGet 的区别：后者只认 data 行，适合纯 Flux<String>；这里能区分 event: chunk / event: trace。
 */
export async function streamSse(
  url: string,
  params: Record<string, string>,
  handlers: SseHandlers,
  signal?: AbortSignal
): Promise<void> {
  const query = new URLSearchParams(params).toString()
  const response = await fetch(`${url}?${query}`, {
    signal,
    headers: { Accept: 'text/event-stream' }
  })
  if (!response.ok || !response.body) {
    throw new Error(`流式请求失败：HTTP ${response.status}`)
  }

  const reader = response.body.getReader()
  const decoder = new TextDecoder('utf-8')
  let buffer = ''

  const dispatch = (block: string) => {
    let event = 'message'
    const data: string[] = []
    for (const raw of block.split('\n')) {
      const line = raw.endsWith('\r') ? raw.slice(0, -1) : raw
      if (line.startsWith('event:')) event = line.slice(6).trim()
      else if (line.startsWith('data:')) data.push(line.slice(5).trimStart())
    }
    if (data.length === 0) return
    const payload = data.join('\n')
    if (event === 'message' || event === 'chunk') handlers.onChunk?.(payload)
    else handlers.onEvent?.(event, payload)
  }

  while (true) {
    const { done, value } = await reader.read()
    if (done) break
    buffer += decoder.decode(value, { stream: true })
    const events = buffer.split('\n\n')
    buffer = events.pop() || ''
    for (const block of events) dispatch(block)
  }
  if (buffer.trim()) dispatch(buffer)
}

/**
 * POST + SSE：用于提交较长文本并消费命名事件流。
 * 非 2xx 响应按 JSON 错误体解析，避免把后端错误当成流内容。
 */
export async function streamPostSse(
  url: string,
  body: unknown,
  handlers: SseHandlers,
  signal?: AbortSignal
): Promise<void> {
  const response = await fetch(url, {
    method: 'POST',
    signal,
    headers: {
      'Content-Type': 'application/json',
      Accept: 'text/event-stream'
    },
    body: JSON.stringify(body)
  })

  if (!response.ok) {
    let message = `请求失败：HTTP ${response.status}`
    try {
      const data = (await response.json()) as { message?: string }
      if (data.message) message = data.message
    } catch {
      // 非 JSON 错误响应保留状态码
    }
    throw new Error(message)
  }
  if (!response.body) throw new Error('浏览器未收到流式响应体')

  const reader = response.body.getReader()
  const decoder = new TextDecoder('utf-8')
  let buffer = ''

  const dispatch = (block: string) => {
    let event = 'message'
    const data: string[] = []
    for (const raw of block.split('\n')) {
      const line = raw.endsWith('\r') ? raw.slice(0, -1) : raw
      if (line.startsWith('event:')) event = line.slice(6).trim()
      else if (line.startsWith('data:')) data.push(line.slice(5).trimStart())
    }
    if (data.length === 0) return
    const payload = data.join('\n')
    if (event === 'message' || event === 'chunk') handlers.onChunk?.(payload)
    else handlers.onEvent?.(event, payload)
  }

  while (true) {
    const { done, value } = await reader.read()
    if (done) break
    buffer += decoder.decode(value, { stream: true })
    const events = buffer.split('\n\n')
    buffer = events.pop() || ''
    for (const block of events) dispatch(block)
  }
  if (buffer.trim()) dispatch(buffer)
}
