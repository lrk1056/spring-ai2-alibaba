/// <reference types="vite/client" />

interface ImportMetaEnv {
  readonly VITE_API_CHAT: string
  readonly VITE_API_PROMPT: string
  readonly VITE_API_STRUCTURED: string
  readonly VITE_API_SESSION: string
  readonly VITE_API_SESSION_REDIS: string
  readonly VITE_API_SESSION_MYSQL: string
  readonly VITE_API_TOOLS: string
  readonly VITE_API_MCP_INVOKE: string
  readonly VITE_API_MCP_CLIENT: string
  readonly VITE_API_VECTOR: string
  readonly VITE_API_SANDBOX: string
  readonly VITE_API_NL2SQL?: string
}

interface ImportMeta {
  readonly env: ImportMetaEnv
}
