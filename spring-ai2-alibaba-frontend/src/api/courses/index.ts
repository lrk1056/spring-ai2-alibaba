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
  mcpInvoke: createApi(env.VITE_API_MCP_INVOKE),
  mcpClient: createApi(env.VITE_API_MCP_CLIENT),
  vector: createApi(env.VITE_API_VECTOR)
}

/** 各课程流式接口的完整地址，供 streamGet 使用 */
export const streamUrls = {
  chat: `${env.VITE_API_CHAT}/chat/stream`,
  session: `${env.VITE_API_SESSION}/memory/chat/stream`,
  sessionRedis: `${env.VITE_API_SESSION_REDIS}/memory/redis/chat/stream`,
  sessionMysql: `${env.VITE_API_SESSION_MYSQL}/memory/mysql/chat/stream`
}
