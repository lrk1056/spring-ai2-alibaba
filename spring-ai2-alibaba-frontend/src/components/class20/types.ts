/** 课程20 NL2SQL 页面共享的数据结构 */

export type Nl2SqlMode = 'simple' | 'chat'

export interface VectorDocument {
  id: string
  vectorType: 'schema' | 'evidence' | string
  title: string
  text: string
  evidenceType?: string | null
  createdAt?: string
}

export interface VectorSearchResult {
  id: string
  text: string
  score?: number | null
  metadata: Record<string, unknown>
}

export interface Nl2SqlResult {
  question: string
  sql: string
  columns: string[]
  rows: Record<string, unknown>[]
  rowCount: number
  answer: string
  elapsedMs: number
}

export interface HistoryEntry {
  question: string
  mode: Nl2SqlMode
  rows?: number
  ok: boolean
  at: number
}

/** 业务知识类型：value 与后端 metadata.evidenceType 一致 */
export const EVIDENCE_TYPES: Record<string, { label: string; cls: string }> = {
  term: { label: '业务术语', cls: 'term' },
  metric: { label: '指标口径', cls: 'metric' },
  rule: { label: '查询规则', cls: 'rule' },
  sql: { label: '示例 SQL', cls: 'sql' }
}
