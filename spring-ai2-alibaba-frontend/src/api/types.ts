/** 课程1：后端 /chat/trace 返回的请求 / 响应快照 */
export interface ChatTraceUsage {
  promptTokens?: number | null
  completionTokens?: number | null
  totalTokens?: number | null
}

export interface ChatTraceMessage {
  role: string
  content: string
}

export interface ChatTrace {
  request: {
    model?: string | null
    temperature?: number | null
    maxTokens?: number | null
    stream: boolean
    messages: ChatTraceMessage[]
  }
  response: {
    content: string
    model?: string | null
    finishReason?: string | null
    usage?: ChatTraceUsage | null
    elapsedMs: number
    chunks: number
  }
}

/** 课程1：/chat/stream-chat-response 直接下发的原始 ChatResponse（只保留前端会用到的字段） */
export interface RawChatGeneration {
  output?: {
    text?: string | null
    messageType?: string
    [key: string]: unknown
  }
  metadata?: {
    finishReason?: string | null
    finishReasonCategory?: string | null
    [key: string]: unknown
  }
}

export interface RawChatResponse {
  result?: RawChatGeneration
  results?: RawChatGeneration[]
  metadata?: {
    id?: string | null
    model?: string | null
    usage?: ChatTraceUsage | null
    [key: string]: unknown
  }
}

/** 前端按原始 ChatResponse 分片自行汇总的请求 / 响应视图 */
export interface RawChatStream {
  request: {
    stream: true
    messages: ChatTraceMessage[]
  }
  content: string
  chunks: RawChatResponse[]
}
