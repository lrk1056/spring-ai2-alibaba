# 课程25 · SQL Agent 自然语言查库（NL2SQL）— 学习笔记

## 目标
让 Agent 通过一组受控工具把自然语言问题转换为只读 SQL，查询后再用中文总结结果。

## 代码位置
- 模块：`spring-ai-alibaba-example-agent/spring-ai-alibaba-example-agent-core`（端口 8106）
- 配置：`com.lrk.agent.core.sql.SqlAgentConfig`
- 工具（`sql.tools`）：
  - `list_tables` — 列出当前 schema 下的表
  - `get_schema` — 查询指定表的列名、类型、是否可空
  - `check_sql` — 校验是否为安全的只读查询（仅 SELECT/WITH，禁止写操作与多语句）
  - `execute_query` — 执行只读查询，最多返回 10 行
- 数据库：H2 内存库，`src/main/resources/schema.sql` + `data.sql` 启动时初始化（customers / products / orders）
- 接口：`sql.SqlController` → `POST /sql/chat`

## 核心要点
1. 提示词强制流程：不确定表名先 `list_tables` → 查字段用 `get_schema` → 写 SQL 后先 `check_sql` → 通过再 `execute_query`。
2. 工具层做了双重保护：`check_sql` 与 `execute_query` 都拒绝非 SELECT 语句及写操作关键字。
3. 通过 `@Qualifier("sqlAgent")` 在多个 ReactAgent Bean 共存的 core 模块中精确注入。

## 接口示例
```json
POST /sql/chat
{ "message": "销售额最高的商品类别是什么？", "threadId": "sql-demo-1" }
```

## 前端
页面 `/class25`（`SqlAgentView.vue`），代理 `/api/class25` → 8106。

## 降级与配置
- H2 为内存库，重启即恢复演示数据；未配置 `AI_DASHSCOPE_API_KEY` 时返回友好提示。
