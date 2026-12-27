import { createApi } from '../request'

const env = import.meta.env

/** 每个课程一个独立 axios 实例，基址来自环境变量 */
export const api = {
  chat: createApi(env.VITE_API_CHAT),
  prompt: createApi(env.VITE_API_PROMPT),
  structured: createApi(env.VITE_API_STRUCTURED),
  session: createApi(env.VITE_API_SESSION),
  sessionRedis: createApi(env.VITE_API_SESSION_REDIS),
  sessionMysql: createApi(env.VITE_API_SESSION_MYSQL),
  tools: createApi(env.VITE_API_TOOLS),
  mcpAuth: createApi(env.VITE_API_MCP_AUTH || '/api/class22'),
  mcpInvoke: createApi(env.VITE_API_MCP_INVOKE),
  mcpClient: createApi(env.VITE_API_MCP_CLIENT),
  mcpServer: createApi(env.VITE_API_MCP_SERVER),
  vector: createApi(env.VITE_API_VECTOR),
  skill: createApi(env.VITE_API_SKILL),
  milvus: createApi(env.VITE_API_MILVUS),
  decision: createApi(env.VITE_API_DECISION || '/api/class12'),
  simpleRag: createApi(env.VITE_API_SIMPLE_RAG || '/api/class13'),
  compliance: createApi(env.VITE_API_COMPLIANCE || '/api/class14'),
  multimodal: createApi(env.VITE_API_MULTIMODAL || '/api/class15'),
  evaluation: createApi(env.VITE_API_EVALUATION || '/api/class16'),
  sanbox: createApi(env.VITE_API_SANDBOX || '/api/class17'),
  esRag: createApi(env.VITE_API_ES_RAG || '/api/class18'),
  nl2sql: createApi(env.VITE_API_NL2SQL || '/api/class20'),
  observability: createApi(env.VITE_API_OBSERVABILITY || '/api/class21'),
  // 课程23~31：Agent 示例（同端口多示例通过 /api/classN 前缀区分）
  class23: createApi(env.VITE_API_CLASS23 || '/api/class23'),
  class24: createApi(env.VITE_API_CLASS24 || '/api/class24'),
  class25: createApi(env.VITE_API_CLASS25 || '/api/class25'),
  class26: createApi(env.VITE_API_CLASS26 || '/api/class26'),
  class27: createApi(env.VITE_API_CLASS27 || '/api/class27'),
  class28: createApi(env.VITE_API_CLASS28 || '/api/class28'),
  class29: createApi(env.VITE_API_CLASS29 || '/api/class29'),
  class30: createApi(env.VITE_API_CLASS30 || '/api/class30'),
  class31: createApi(env.VITE_API_CLASS31 || '/api/class31')
}

/** 各课程流式接口的完整地址，供 streamGet 使用 */
export const streamUrls = {
  chat: `${env.VITE_API_CHAT}/chat/stream`,
  chatStreamResponse: `${env.VITE_API_CHAT}/chat/stream-response`,
  chatRaw: `${env.VITE_API_CHAT}/chat/stream-chat-response`,
  chatTraceStream: `${env.VITE_API_CHAT}/chat/trace/stream`,
  promptSystem: `${env.VITE_API_PROMPT}/prompt/system/stream`,
  promptUser: `${env.VITE_API_PROMPT}/prompt/user/stream`,
  promptTemplate: `${env.VITE_API_PROMPT}/prompt/template/stream`,
  promptCompare: `${env.VITE_API_PROMPT}/prompt/compare/stream`,
  toolsWeather: `${env.VITE_API_TOOLS}/tools/weather/stream`,
  toolsDate: `${env.VITE_API_TOOLS}/tools/date/stream`,
  toolsOrder: `${env.VITE_API_TOOLS}/tools/order/stream`,
  mcpChat: `${env.VITE_API_MCP_CLIENT}/client/chat/stream`,
  mcpChatOnly: `${env.VITE_API_MCP_CLIENT}/client/chat/mcp-only/stream`,
  mcpLocal: `${env.VITE_API_MCP_INVOKE}/mcp/local/stream`,
  mcpSse: `${env.VITE_API_MCP_INVOKE}/mcp/sse/stream`,
  mcpStreamable: `${env.VITE_API_MCP_INVOKE}/mcp/streamable/stream`,
  mcpStdio: `${env.VITE_API_MCP_INVOKE}/mcp/stdio/stream`,
  session: `${env.VITE_API_SESSION}/memory/chat/stream`,
  sessionRedis: `${env.VITE_API_SESSION_REDIS}/memory/redis/chat/stream`,
  sessionMysql: `${env.VITE_API_SESSION_MYSQL}/memory/mysql/chat/stream`,
  skillChat: `${env.VITE_API_SKILL}/skill/chat/stream`,
  milvusRagChat: `${env.VITE_API_MILVUS}/milvus/rag/chat/stream`,
  esRagChat: `${env.VITE_API_ES_RAG}/es/rag/chat/stream`,
  esRagHydeChat: `${env.VITE_API_ES_RAG}/es/hyde/chat/stream`,
  esRagComponentChat: `${env.VITE_API_ES_RAG}/es/component/chat/stream`,
  observabilityChat: `${env.VITE_API_OBSERVABILITY || '/api/class21'}/observability/chat/stream`,
  observabilityTools: `${env.VITE_API_OBSERVABILITY || '/api/class21'}/observability/tools/stream`
}
