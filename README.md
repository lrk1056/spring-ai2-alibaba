# Spring AI Alibaba 2.1 课程示例

[![Java](https://img.shields.io/badge/Java-21-ED8B00?logo=openjdk&logoColor=white)](https://openjdk.org/)
[![Spring Boot](https://img.shields.io/badge/Spring%20Boot-4.2.0-6DB33F?logo=springboot&logoColor=white)](https://spring.io/projects/spring-boot)
[![Spring AI](https://img.shields.io/badge/Spring%20AI-2.1.0-6DB33F)](https://spring.io/projects/spring-ai)
[![Vue](https://img.shields.io/badge/Vue-3.5-42B883?logo=vuedotjs&logoColor=white)](https://vuejs.org/)
[![License](https://img.shields.io/badge/License-Apache--2.0-blue.svg)](LICENSE)
[![GitHub stars](https://img.shields.io/github/stars/lrk1056/spring-ai2-alibaba?style=social)](https://github.com/lrk1056/spring-ai2-alibaba)
[![Gitee stars](https://gitee.com/liurenkui/spring-ai2-alibaba/badge/star.svg?theme=dark)](https://gitee.com/liurenkui/spring-ai2-alibaba)

一套面向 Spring AI Alibaba 2.1 的**多模块课程示例仓库**，覆盖聊天、提示词、结构化输出、会话记忆、工具调用、MCP、向量检索、Skill、Milvus RAG、DecisionModel、Redis Simple RAG、百炼应用（应用编排、qwen-long 长文档、云端知识库）、多模态、质量评估，以及 Agent（ReactAgent / RAG Agent / SQL Agent / Skills / Graph 可视化与 Studio / LLM 审校 / 航班预订客服 / A2A / 语音助手）等主题。每个课程模块都可以独立启动，并配套 `api.http` 与中文学习笔记；前端提供一个统一的 Vue 3 控制台，按课程页面联调后端接口。

> 本项目用于学习与演示，不是生产级框架。接口默认无鉴权，请勿直接暴露到公网。

---

## 功能覆盖

- **基础对话**：`ChatClient`、Advisor、同步/流式响应
- **提示词工程**：`PromptTemplate`、系统提示词、参数化模板
- **结构化输出**：Java Record / Bean 映射、JSON 输出约束
- **会话记忆**：内存、Redis、MySQL 三种 `ChatMemory` 存储
- **工具调用**：`@Tool` 方法、函数回调、多轮工具编排
- **MCP**：MCP Server、MCP Client、MCP 调用与降级
- **向量检索**：`VectorStore`、相似度搜索、元数据过滤
- **Skill**：基于文件系统的技能注册与调用
- **Milvus RAG**：Collection 管理、文档 CRUD、相似度召回、`QuestionAnswerAdvisor` 同步/SSE 问答
- **DecisionModel**：选择、是非、评分三类结构化决策，一次调用完成工单分诊
- **Redis Simple RAG**：多格式文档解析、Token 分块、批量 Embedding、Redis 向量检索与 `QuestionAnswerAdvisor` 问答
- **百炼应用 Agent**：通过应用 ID 调用已编排的内容合规审核应用，使用 `DashScopeAgent` 与会话 ID 输出 SSE 流式报告
- **长文档分析**：`DashScopeDocumentAnalysisAdvisor` + qwen-long，上传文件或使用 URL 分析长文档
- **云端知识库**：`DashScopeDocumentCloudReader` / `DashScopeCloudStore` / `DocumentRetrievalAdvisor` 完成导入、检索与问答
- **多模态**：`DashScopeImageModel` 文生图（提交百炼任务 + 轮询）、`TextToSpeechModel` 语音合成（同步 / 流式）、qwen3-asr 语音识别
- **质量评估**：内置 RAG 链路 + 5 个 Evaluator（相关性 / 事实性 / 正确性 / 忠实度），让 LLM 当裁判输出 pass/fail
- **沙箱工具**：Docker 沙箱执行 Python / Shell / 浏览器导航，本地函数与沙箱工具双引擎编排（ReactAgent 图编排 / ChatClient 直连），容器按会话复用
- **Agent 框架**：ReactAgent（文件读写工具 + 记忆）、RAG Agent、SQL Agent、Skills Agent（SKILL.md 按需加载）、LLM 审校（SequentialAgent + Hook）、航班预订客服（预订工具 + 数据联动）、A2A 服务端 / 客户端（AgentCard + JSON-RPC）、Graph 可视化（Mermaid / PlantUML 导出 + Spring AI Alibaba Studio 集成）
- **语音助手**：框架事件流版（`TranscriptionModel` / `TextToSpeechModel`）与 DashScope SDK 版（`Recognition` / `SpeechSynthesizer`），WebSocket 事件流 + 浏览器录音 / 播放
- **统一前端**：Vue 3 + TypeScript + Vite，覆盖 `/class1` ～ `/class31` 页面

---

## 课程与端口

| 课程 | 工程模块 | 端口 | 学习笔记 |
|---|---|---|---|
| 1 | `spring-ai2-alibaba-example-chat` | 8081 | [基础聊天与 Advisor](doc/课程1-基础聊天与Advisor-学习笔记.md) |
| 2 | `spring-ai2-alibaba-example-prompt` | 8082 | [提示词与模板](doc/课程2-提示词与模板-学习笔记.md) |
| 3 | `spring-ai2-alibaba-example-structured-output` | 8083 | [结构化输出](doc/课程3-结构化输出-学习笔记.md) |
| 4 | `spring-ai2-alibaba-example-session-memory` | 8084 | [内存会话记忆](doc/课程4-内存会话记忆-学习笔记.md) |
| 5 | `spring-ai2-alibaba-example-session-memory-redis` | 8085 | [Redis 会话记忆](doc/课程5-Redis会话记忆-学习笔记.md) |
| 6 | `spring-ai2-alibaba-example-session-memory-mysql` | 8086 | [MySQL 会话记忆](doc/课程6-MySQL会话记忆-学习笔记.md) |
| 7 | `spring-ai2-alibaba-example-tools` | 8087 | [工具调用](doc/课程7-工具调用-学习笔记.md) |
| 8-2 | `spring-ai2-alibaba-example-mcp-server` | 8088 | [MCP Server](doc/课程8工程2-MCPServer-学习笔记.md) |
| 8-3 | `spring-ai2-alibaba-example-mcp-client` | 8089 | [MCP Client 与降级](doc/课程8工程3-MCPClient与降级-学习笔记.md) |
| 8-1 | `spring-ai2-alibaba-example-mcp-invoke` | 8090 | [MCP 调用](doc/课程8工程1-MCP调用-学习笔记.md) |
| 9 | `spring-ai2-alibaba-example-vector` | 8091 | [向量与相似度](doc/课程9-向量与相似度-学习笔记.md) |
| 10 | `spring-ai2-alibaba-example-skill` | 8092 | [Skill 技能](doc/课程10-Skill技能-学习笔记.md) |
| 11 | `spring-ai2-alibaba-example-milvus` | 8093 | [Milvus 向量库与 RAG](doc/课程11-Milvus向量库与RAG-学习笔记.md) |
| 12 | `spring-ai2-alibaba-example-decision` | 8094 | [DecisionModel 抉择模型](doc/课程12-DecisionModel抉择模型-学习笔记.md) |
| 13 | `spring-ai2-alibaba-example-simple-rag` | 8095 | [Redis Simple RAG](doc/课程13-Redis-SimpleRAG-学习笔记.md) |
| 14 | `spring-ai2-alibaba-example-bailian-agent` | 8096 | [百炼应用三件套](doc/课程14-百炼应用内容合规审核-学习笔记.md) |
| 15 | `spring-ai2-alibaba-example-multimodal` | 8097 | [多模态示例](doc/课程15-多模态示例-学习笔记.md) |
| 16 | `spring-ai2-alibaba-example-evaluation` | 8098 | [质量评估](doc/课程16-质量评估-学习笔记.md) |
| 17 | `spring-ai2-alibaba-example-sanbox` | 8099 | [沙箱工具](doc/课程17-沙箱工具-学习笔记.md) |
| 18 | `spring-ai2-alibaba-example-elasticsearch-rag` | 8100 | [Elasticsearch 混合检索 RAG](doc/课程18-Elasticsearch混合检索RAG-学习笔记.md) |
| 19 | `spring-ai2-alibaba-example-sql` | 8101 | [NL2SQL 自然语言查询数据库](doc/课程19-NL2SQL自然语言查询数据库-学习笔记.md) |
| 20 | `spring-ai2-alibaba-example-nl2sql` | 8102 | [NL2SQL 完整链路与 Graph 编排](doc/课程20-NL2SQL完整链路与Graph编排-学习笔记.md) |
| 21 | `spring-ai2-alibaba-example-observability` | 8103 | [可观测性（Observation + Zipkin）](doc/课程21-可观测性-学习笔记.md) |
| 22 | `spring-ai-alibaba-mcp-example-auth`（client 8104 / server 8105） | 8104 / 8105 | [MCP 鉴权双模式（自定义 Header / API Key / OAuth2）](doc/课程22-MCP鉴权双模式-学习笔记.md) |
| 23 | `spring-ai-alibaba-example-agent-core`（/react） | 8106 | [ReactAgent 工具与记忆](doc/课程23-ReactAgent工具与记忆-学习笔记.md) |
| 24 | `spring-ai-alibaba-example-agent-core`（/rag） | 8106 | [RAG Agent 知识问答](doc/课程24-RAG-Agent知识问答-学习笔记.md) |
| 25 | `spring-ai-alibaba-example-agent-core`（/sql） | 8106 | [SQL Agent 自然语言查库](doc/课程25-SQL-Agent自然语言查库-学习笔记.md) |
| 26 | `spring-ai-alibaba-example-agent-core`（/skills） | 8106 | [Skills Agent 技能机制](doc/课程26-Skills-Agent技能机制-学习笔记.md) |
| 27 | `spring-ai-alibaba-example-agent-graph` | 8107 | [Graph 可视化与 Studio 集成](doc/课程27-Graph可视化与Studio集成-学习笔记.md) |
| 28 | `spring-ai-alibaba-example-agent-auditor` | 8108 | [LLM 审校多 Agent 编排](doc/课程28-LLM审校多Agent编排-学习笔记.md) |
| 29 | `spring-ai-alibaba-example-agent-flight` | 8109 | [航班预订客服](doc/课程29-航班预订客服Agent-学习笔记.md) |
| 30 | `spring-ai-alibaba-example-agent-a2a-server`（服务端 8110）/ `a2a-client`（客户端 8111） | 8110 / 8111 | [A2A 服务端与客户端](doc/课程30-A2A服务端与客户端-学习笔记.md) |
| 31 | `spring-ai-alibaba-example-agent-voice` | 8112 | [语音助手（框架事件流 / DashScope SDK）](doc/课程31-语音助手-学习笔记.md) |
| 前端 | `spring-ai2-alibaba-frontend` | 5173 | [前端说明](spring-ai2-alibaba-frontend/README.md) |

完整课程索引见 [doc/README.md](doc/README.md)。

---

## 界面预览

> 截图为本地开发环境（Vite 开发服务器）的实际页面，点击图片可查看原图。

| 课程 | 预览 | 课程 | 预览 |
|---|---|---|---|
| **1. 基础聊天与 Advisor** | [![课程 1](doc/assets/课程%201.jpeg)](doc/assets/课程%201.jpeg) | **2. 提示词与模板** | [![课程 2](doc/assets/课程%202.jpeg)](doc/assets/课程%202.jpeg) |
| **3. 结构化输出** | [![课程 3](doc/assets/课程%203.jpeg)](doc/assets/课程%203.jpeg) | **4. 内存会话记忆** | [![课程 4](doc/assets/课程%204.jpeg)](doc/assets/课程%204.jpeg) |
| **5. Redis 会话记忆** | [![课程 5](doc/assets/课程%205.jpeg)](doc/assets/课程%205.jpeg) | **6. MySQL 会话记忆** | [![课程 6](doc/assets/课程%206.jpeg)](doc/assets/课程%206.jpeg) |
| **7. 工具调用** | [![课程 7](doc/assets/课程%207.jpeg)](doc/assets/课程%207.jpeg) | **8. MCP Server / Client / 降级** | [![课程 8](doc/assets/课程%208.jpeg)](doc/assets/课程%208.jpeg) |
| **9. 向量与相似度** | [![课程 9](doc/assets/课程%209.jpeg)](doc/assets/课程%209.jpeg) | **10. Skill 技能** | [![课程 10](doc/assets/课程%2010.jpeg)](doc/assets/课程%2010.jpeg) |
| **11. Milvus 向量库与 RAG** | [![课程 11](doc/assets/课程%2011.jpeg)](doc/assets/课程%2011.jpeg) | **12. DecisionModel 抉择模型** | [![课程 12](doc/assets/课程%2012.jpeg)](doc/assets/课程%2012.jpeg) |

### 课程 13：Redis Simple RAG

| 知识库加载与向量检索 | RAG 问答：当前结果 / 命中片段 | 系统提示词 |
|---|---|---|
| [![课程 13-1：知识库加载与向量检索](doc/assets/课程%2013-1.jpeg)](doc/assets/课程%2013-1.jpeg) | [![课程 13-2：RAG 问答左右分屏](doc/assets/课程%2013-2.jpeg)](doc/assets/课程%2013-2.jpeg) | [![课程 13-3：系统提示词](doc/assets/课程%2013-3.jpeg)](doc/assets/课程%2013-3.jpeg) |

### 课程 14：百炼 Agent（应用编排 · 长文档分析 · 云端知识库）

| 合规审核（应用编排 + SSE） | 长文档分析（文档 URL） | 长文档分析（上传 PDF） | 云端知识库（导入 + 检索问答） |
|---|---|---|---|
| [![课程 14-1：合规审核](doc/assets/课程%2014-1.jpeg)](doc/assets/课程%2014-1.jpeg) | [![课程 14-2：长文档分析 · 文档 URL](doc/assets/课程%2014-2.jpeg)](doc/assets/课程%2014-2.jpeg) | [![课程 14-3：长文档分析 · 上传 PDF](doc/assets/课程%2014-3.jpeg)](doc/assets/课程%2014-3.jpeg) | [![课程 14-4：云端知识库](doc/assets/课程%2014-4.jpeg)](doc/assets/课程%2014-4.jpeg) |

### 课程 15：多模态（文生图 · 语音合成 · 语音识别）

| 文生图（提示词 → 百炼任务轮询 → 图片 URL） | 语音合成（TextToSpeechModel · 在线试听） |
|---|---|
| [![课程 15-1：文生图](doc/assets/课程%2015-1.jpeg)](doc/assets/课程%2015-1.jpeg) | [![课程 15-2：语音合成](doc/assets/课程%2015-2.jpeg)](doc/assets/课程%2015-2.jpeg) |

### 课程 16：质量评估（内置 RAG · LLM 当裁判）

| 评估问题输入 + 5 个评估器结果（通过 / 未通过、耗时） |
|---|
| [![课程 16：质量评估](doc/assets/课程%2016.jpeg)](doc/assets/课程%2016.jpeg) |

### 课程 17：沙箱工具（Docker 沙箱 · 双引擎编排）

| ReactAgent 引擎（图编排 · 浏览器导航 + Python 斐波那契） | ChatClient 引擎（模型直连 · 计算器 / 天气 / Shell 列目录） |
|---|---|
| [![课程 17-1：ReactAgent 引擎运行效果](doc/assets/课程%2017-1.jpeg)](doc/assets/课程%2017-1.jpeg) | [![课程 17-2：ChatClient 引擎运行效果](doc/assets/课程%2017-2.jpeg)](doc/assets/课程%2017-2.jpeg) |

### 课程 18：Elasticsearch 混合检索 RAG（标签页布局 · 按钮带 endpoint 与后端流程链）

| 检索对照 · kNN 基线 | 检索对照 · BM25+kNN（RRF 融合） | 检索对照 · HyDE（假设性文档） |
|---|---|---|
| [![课程 18-1：检索对照 kNN 基线](doc/assets/课程%2018-1.jpeg)](doc/assets/课程%2018-1.jpeg) | [![课程 18-2：检索对照 BM25+kNN 混合检索](doc/assets/课程%2018-2.jpeg)](doc/assets/课程%2018-2.jpeg) | [![课程 18-3：检索对照 HyDE 检索](doc/assets/课程%2018-3.jpeg)](doc/assets/课程%2018-3.jpeg) |
| **检索对照 · kNN + Rerank（精排）** | **RAG 问答 · kNN 基线（QuestionAnswerAdvisor）** | **RAG 问答 · HyDE 链路** |
| [![课程 18-4：检索对照 kNN + Rerank](doc/assets/课程%2018-4.jpeg)](doc/assets/课程%2018-4.jpeg) | [![课程 18-5：RAG 问答 kNN 基线](doc/assets/课程%2018-5.jpeg)](doc/assets/课程%2018-5.jpeg) | [![课程 18-6：RAG 问答 HyDE 链路](doc/assets/课程%2018-6.jpeg)](doc/assets/课程%2018-6.jpeg) |
| **RAG 问答 · component 完整链（改写→HyDE→扩展→混合检索→精排）** | | |
| [![课程 18-7：RAG 问答 component 完整链](doc/assets/课程%2018-7.jpeg)](doc/assets/课程%2018-7.jpeg) | | |

### 课程 19：NL2SQL 自然语言查库（只读 SELECT · 写操作 / 超范围问题 417 拒绝）

| 自然语言生成 SQL 并执行（Craig Walls 写了几本书？） | 写操作被拒绝：HTTP 417 与模型拒绝原因 |
|---|---|
| [![课程 19：自然语言查库 · 生成 SQL 并执行](doc/assets/课程19.jpeg)](doc/assets/课程19.jpeg) | [![课程 19-2：写操作被拒绝（HTTP 417）](doc/assets/课程19-2.jpeg)](doc/assets/课程19-2.jpeg) |

### 课程 20：NL2SQL 完整链路与 Graph 编排（查询台 · 知识库 · 检索测试）

| 查询台 · 顺序链路（`/nl2sql/simple`） | 查询台 · Graph 编排（`/nl2sql/chat`） |
|---|---|
| [![课程 20-1：查询台 · 顺序链路，最近 30 天销量最高的 5 个商品](doc/assets/课程20-1.jpeg)](doc/assets/课程20-1.jpeg) | [![课程 20-2：查询台 · Graph 编排，各城市已完成订单总金额](doc/assets/课程20-2.jpeg)](doc/assets/课程20-2.jpeg) |
| **检索测试 · 向量召回（`/nl2sql/vector/search`）** | **知识库 · 表结构与业务知识（`/nl2sql/vector/*`）** |
| [![课程 20-3：检索测试，订单金额和用户城市命中表结构](doc/assets/课程20-3.jpeg)](doc/assets/课程20-3.jpeg) | [![课程 20-5：知识库，表结构已入库并写入业务知识](doc/assets/课程20-5.jpeg)](doc/assets/课程20-5.jpeg) |

### 课程 21：可观测性（Observation + Zipkin）

| 对话链路（`/observability/chat/stream`） | 工具调用（`/observability/tools/stream`） |
|---|---|
| [![课程 21-1：对话链路，流式输出与 X-Trace-Id](doc/assets/课程%2021-1.jpeg)](doc/assets/课程%2021-1.jpeg) | [![课程 21-2：工具调用，模型自动调用本地天气工具](doc/assets/课程%2021-2.jpeg)](doc/assets/课程%2021-2.jpeg) |
| **Zipkin 链路 · 工具调用（模型 Span + 工具 Span）** | **自定义 ObservationHandler（页面展示开始 / 结束事件）** |
| [![课程 21-3：Zipkin 工具调用链路，10 个 Span，含 execute_tool getWeatherService](doc/assets/课程21-3.jpeg)](doc/assets/课程21-3.jpeg) | [![课程 21-4：自定义 Handler 页面，展示回答、traceId 与观测事件](doc/assets/课程%2021-4.jpeg)](doc/assets/课程%2021-4.jpeg) |
| **Zipkin Tags · prompt 原文与低基数标签** | **向量与图片（Embedding 维度 / 文生图预览）** |
| [![课程 21-5：Zipkin 标签中可见 gen_ai.prompt 原文“你是谁啊”与测试低基数标签](doc/assets/课程21-5.jpeg)](doc/assets/课程21-5.jpeg) | [![课程 21-6：向量与图片页，展示向量维度、耗时与文生图结果](doc/assets/课程21-6.jpeg)](doc/assets/课程21-6.jpeg) |

### 课程 22：MCP 鉴权双模式（自定义 Header / API Key · 有权限与无权限对照）

| 自定义 Header · 有权限（`token-1: yingzi-1`） | 自定义 Header · 无权限（`token-1: invalid-token`） |
|---|---|
| [![课程 22-2：自定义 Header 有权限，工具列表可见并成功回答北京时间与客户端本地信息](doc/assets/课程22-2.jpeg)](doc/assets/课程22-2.jpeg) | [![课程 22-1：自定义 Header 无权限，工具列表不可见并提示 MCP 鉴权失败 401](doc/assets/课程22-1.jpeg)](doc/assets/课程22-1.jpeg) |
| **API Key · 有权限（`X-API-Key: mycustomapikey`）** | **API Key · 无权限（`X-API-Key: invalid-apikey`）** |
| [![课程 22-3：API Key 有权限，getSecureWeather 成功返回上海天气与客户端本地信息](doc/assets/课程22-3.jpeg)](doc/assets/课程22-3.jpeg) | [![课程 22-4：API Key 无权限，同样返回 MCP 鉴权失败 401](doc/assets/课程22-4.jpeg)](doc/assets/课程22-4.jpeg) |

### 课程 23：ReactAgent 工具与记忆

| 对话调试（read_file / write_file 工具调用 + MemorySaver 多轮记忆） |
|---|
| [![课程 23：ReactAgent 对话调试与工具调用](doc/assets/课程%2023.jpeg)](doc/assets/课程%2023.jpeg) |

### 课程 24：RAG Agent 知识问答

| 对话调试（retrieve_knowledge 工具 + 知识库检索） |
|---|
| [![课程 24：RAG Agent 知识问答](doc/assets/课程%2024.jpeg)](doc/assets/课程%2024.jpeg) |

### 课程 25：SQL Agent 自然语言查库

| 对话调试（list_tables → get_schema → check_sql → execute_query） |
|---|
| [![课程 25：SQL Agent 自然语言查库](doc/assets/课程%2025.jpeg)](doc/assets/课程%2025.jpeg) |

### 课程 26：Skills Agent 技能机制

| 技能清单（code-review / sql-tuning）+ 代码评审对话 |
|---|
| [![课程 26：Skills Agent 技能机制](doc/assets/课程%2026.jpeg)](doc/assets/课程%2026.jpeg) |

### 课程 27：Graph 可视化与 Studio 集成

| 流程图预览（Mermaid 渲染） | 图定义源码（预览 / 源码 tab 切换） |
|---|---|
| [![课程 27-1：Mermaid 流程图预览](doc/assets/课程%2027-1.jpeg)](doc/assets/课程%2027-1.jpeg) | [![课程 27-2：图定义源码](doc/assets/课程%2027-2.jpeg)](doc/assets/课程%2027-2.jpeg) |
| **Studio 调试台首页（Agents / Graphs）** | **Studio 图详情页（Graph: article_agent）** |
| [![课程 27-3：Studio 调试台首页](doc/assets/课程%2027-3.jpeg)](doc/assets/课程%2027-3.jpeg) | [![课程 27-4：Studio 图详情页](doc/assets/课程%2027-4.jpeg)](doc/assets/课程%2027-4.jpeg) |

### 课程 28：LLM 审校多 Agent 编排

| 审校输入 + critic_agent 核查发现 + reviser_agent 修订后答案 |
|---|
| [![课程 28：LLM 审校多 Agent 编排](doc/assets/课程%2028.jpeg)](doc/assets/课程%2028.jpeg) |

### 课程 29：航班预订客服

| 对话调试 + 当前预订数据（查询 / 改期 / 取消） |
|---|
| [![课程 29：航班预订客服](doc/assets/课程%2029.jpeg)](doc/assets/课程%2029.jpeg) |

### 课程 30：A2A 服务端 / 客户端

| 服务端页签（AgentCard / JSON-RPC 调用地址） | 客户端页签（远程调用 SaaAgent） |
|---|---|
| [![课程 30：A2A 服务端页签](doc/assets/课程%2030.jpeg)](doc/assets/课程%2030.jpeg) | [![课程 30-2：A2A 客户端页签](doc/assets/课程%2030-2.jpeg)](doc/assets/课程%2030-2.jpeg) |

### 课程 31：语音助手（框架事件流 / DashScope SDK）

| 框架事件流版（WebSocket 语音链路 + 事件日志 + 调用链路说明） |
|---|
| [![课程 31：语音助手框架事件流版](doc/assets/课程%2031-1.jpeg)](doc/assets/课程%2031-1.jpeg) |

---

## 技术栈

| 层次 | 技术 |
|---|---|
| 语言与运行时 | Java 21 |
| 后端框架 | Spring Boot 4.2.0 |
| AI 能力 | Spring AI 2.1.0、Spring AI Alibaba 2.1.0.1 |
| 模型服务 | 阿里云百炼 DashScope（`qwen-plus`、`text-embedding-v3`、`decision-model`、`wan2.5-t2i-preview`、`qwen-audio-3.1-tts-flash`、`cosyvoice-v3-flash`、`fun-asr-realtime`） |
| 数据访问 | MyBatis-Plus 3.5.19、Spring JDBC |
| 工具库 | Hutool 5.8.40、Fastjson2、Guava |
| 向量库 | Milvus Standalone 2.x / 3.x（19530）、Redis Stack / RediSearch（6379） |
| 前端 | Vue 3.5、TypeScript 5.7、Vite 6、Axios、marked、DOMPurify、mermaid |
| 构建 | Maven 3.9+、npm |

---

## 架构示意

```mermaid
flowchart LR
    FE["Vue 3 前端 :5173"] -->|"/api/class1 .. /api/class31"| VITE["Vite 代理"]
    VITE --> BE["Spring Boot 模块 :8081 - :8112"]
    BE --> DS["DashScope / Qwen / decision-model"]
    BE --> MYSQL["MySQL :3306"]
    BE --> REDIS["Redis :6379"]
    BE --> MILVUS["Milvus :19530"]
    BE --> MCP["外部 MCP Server"]
```

前端通过 Vite 代理把 `/api/classN` 转发到对应后端端口，浏览器侧保持同源，避免跨域配置。

---

## 项目结构

```text
spring-ai2-alibaba/
├── pom.xml                         # Maven 聚合与依赖版本管理
├── README.md                       # 项目总览（本文件）
├── LICENSE                         # Apache License 2.0
├── AGENTS.md                       # 仓库协作规范
├── doc/                            # 课程学习笔记与索引
├── spring-ai2-alibaba-example-chat/                 # 8081 基础聊天
├── spring-ai2-alibaba-example-prompt/               # 8082 提示词
├── spring-ai2-alibaba-example-structured-output/    # 8083 结构化输出
├── spring-ai2-alibaba-example-session-memory/       # 8084 内存记忆
├── spring-ai2-alibaba-example-session-memory-redis/ # 8085 Redis 记忆
├── spring-ai2-alibaba-example-session-memory-mysql/ # 8086 MySQL 记忆
├── spring-ai2-alibaba-example-tools/                # 8087 工具调用
├── spring-ai2-alibaba-example-mcp/
│   ├── spring-ai2-alibaba-example-mcp-server/       # 8088 MCP Server
│   ├── spring-ai2-alibaba-example-mcp-client/       # 8089 MCP Client
│   └── spring-ai2-alibaba-example-mcp-invoke/       # 8090 MCP 调用
├── spring-ai2-alibaba-example-vector/               # 8091 向量检索
├── spring-ai2-alibaba-example-skill/                # 8092 Skill
├── spring-ai2-alibaba-example-milvus/               # 8093 Milvus RAG
├── spring-ai2-alibaba-example-decision/             # 8094 DecisionModel
├── spring-ai2-alibaba-example-simple-rag/           # 8095 Redis Simple RAG
├── spring-ai2-alibaba-example-bailian-agent/        # 8096 百炼应用 / 长文档 / 云端知识库
├── spring-ai2-alibaba-example-multimodal/           # 8097 多模态
├── spring-ai2-alibaba-example-evaluation/           # 8098 质量评估
├── spring-ai2-alibaba-example-sanbox/               # 8099 沙箱工具
├── spring-ai2-alibaba-example-elasticsearch-rag/    # 8100 Elasticsearch 混合检索 RAG
├── spring-ai2-alibaba-example-sql/                  # 8101 NL2SQL 自然语言查询数据库
├── spring-ai2-alibaba-example-nl2sql/               # 8102 NL2SQL 完整链路与 Graph 编排
├── spring-ai2-alibaba-example-observability/        # 8103 可观测性
├── spring-ai-alibaba-mcp-example-auth/              # 8104 / 8105 MCP 鉴权双模式
├── spring-ai-alibaba-example-agent/                 # 8106-8112 课程23~31 Agent 与语音助手
│   ├── spring-ai-alibaba-example-agent-core/        # 8106 React / RAG / SQL / Skills
│   ├── spring-ai-alibaba-example-agent-graph/       # 8107 Graph 可视化与 Studio
│   ├── spring-ai-alibaba-example-agent-auditor/     # 8108 LLM 审校
│   ├── spring-ai-alibaba-example-agent-flight/      # 8109 航班预订客服
│   ├── spring-ai-alibaba-example-agent-a2a-server/  # 8110 A2A 服务端
│   ├── spring-ai-alibaba-example-agent-a2a-client/  # 8111 A2A 客户端
│   └── spring-ai-alibaba-example-agent-voice/       # 8112 语音助手（框架版 / SDK 版）
└── spring-ai2-alibaba-frontend/                     # 5173 统一前端
```

每个后端模块的约定：

- 包名统一为 `com.lrk`
- 启动类为 `*Application`
- 配置在 `src/main/resources/application.yaml`
- 接口调试文件为模块根目录下的 `api.http`
- 学习笔记统一放在 `doc/`，并在 `doc/README.md` 建立索引

---

## 环境要求

| 依赖 | 版本/说明 |
|---|---|
| JDK | 21 |
| Maven | 3.9+（仓库未内置 `mvnw`） |
| Node.js | 18+，推荐 20+ |
| MySQL | 8.x，课程 6/7/8-1 使用，默认 `localhost:3306/mydb` |
| Redis | Redis Stack（含 RediSearch），课程 5 使用普通 Redis，课程 13 必须使用 Redis Stack，默认 `localhost:6379` |
| Milvus | Standalone，课程 11 使用，默认 `localhost:19530` |
| DashScope | 需要 `AI_DASHSCOPE_API_KEY`；课程 12 另需工作空间网关地址 |

> MySQL、Redis、Milvus 的连接信息在各模块 `application.yaml` 中，默认值只适用于本地 Docker/开发环境。

---

## 快速开始

### 1. 配置模型密钥

```bash
export AI_DASHSCOPE_API_KEY=sk-你的百炼APIKey
```

Windows PowerShell：

```powershell
$env:AI_DASHSCOPE_API_KEY = "sk-你的百炼APIKey"
```

### 2. 构建后端

```bash
# 仓库根目录
mvn -DskipTests clean package
```

### 3. 启动单个课程模块

```bash
# 以课程 1 为例
mvn -pl spring-ai2-alibaba-example-chat spring-boot:run
```

其他模块替换 `-pl` 后的模块名即可；端口见上方课程表。

### 4. 启动依赖服务（按课程需要）

```bash
# MySQL（课程 6/7/8-1）
docker run -d --name mysql8 -p 3306:3306 \
  -e MYSQL_ROOT_PASSWORD=12345678 \
  -e MYSQL_DATABASE=mydb mysql:8

# Redis（课程 5）
docker run -d --name redis -p 6379:6379 redis:7

# Redis Stack（课程 13，必须带 RediSearch；与课程 5 二选一，端口冲突）
docker run -d --name redis-stack -p 6379:6379 -p 8001:8001 redis/redis-stack:latest

# Milvus（课程 11，建议使用官方 standalone compose）
# 启动后确认 19530 端口可用
```

### 5. 启动前端

```bash
cd spring-ai2-alibaba-frontend
npm install
npm run dev
```

浏览器打开 <http://localhost:5173>，左侧导航进入对应课程页面。

生产构建：

```bash
npm run build
npm run preview
```

---

## 配置说明

| 配置项 | 是否必填 | 说明 |
|---|---|---|
| `AI_DASHSCOPE_API_KEY` | 是 | DashScope 模型调用密钥 |
| `AI_DASHSCOPE_DECISION_BASE_URL` | 课程 12 | 百炼决策模型工作空间地址：`https://{WorkspaceId}.cn-beijing.maas.aliyuncs.com/compatible-mode` |
| `DASHSCOPE_AGENT_APP_ID` | 否 | 课程 14 的百炼应用 ID；默认使用配置中的内容合规审核应用 |
| `REDIS_URL` | 课程 13 | Redis 连接地址，默认 `redis://localhost:6379` |
| `MILVUS_DATABASE` | 否 | Milvus 数据库名，默认 `default`；自定义库需提前创建 |
| `MCP_SSE_URL` | 否 | 覆盖 MCP SSE 端点 |
| `MCP_STREAMABLE_URL` | 否 | 覆盖 MCP Streamable HTTP 端点 |
| `SKILL_PROJECT_DIR` | 否 | 覆盖课程 10 的技能扫描目录 |
| `TAVILY_API_KEY` | 否 | 课程 28 的 web_search 联网搜索密钥；未配置时降级为不联网核验 |
| `DASHSCOPE_WEBSOCKET_URL` | 否 | 课程 31 的业务空间专属 WebSocket 地址（新语音模型推荐使用） |
| MySQL / Redis 连接 | 按模块 | 见各模块 `application.yaml` |

注意事项：

- 课程 11 的集合、索引由 `spring.ai.vectorstore.milvus.initialize-schema: true` 自动创建；`database` 不会自动创建。
- 课程 12 的 `decision-model` 走 System One 协议，必须配置工作空间网关；接口为 `POST /compatible-mode/v1/systemone`。
- 课程 13 必须使用 Redis Stack（RediSearch），启动后会自动创建 `course13-simple-rag-index`；修改 Embedding 维度后需删除旧索引重建。
- 课程 14 包含应用审核、qwen-long 长文档分析与百炼云端知识库三个工作区；三者共用 `AI_DASHSCOPE_API_KEY`，知识库还需要账号具备云端存储与检索权限。
- 课程 16 的 5 个评估接口由 LLM 当裁判，全量评估约 10 次模型调用；通过时返回回答文本，未通过统一返回 `暂无数据`。
- 课程 10 的技能目录默认按模块根目录解析；从仓库根目录启动时可用 `--skill.project-dir` 指定绝对路径。
- MCP 联调顺序：先启动 `mcp-server`（8088），再启动 `mcp-client`（8089）或 `mcp-invoke`（8090）。
- 课程 27 的 Mermaid / PlantUML 图导出不需要 API Key；Studio 调试台地址为 `http://localhost:8107/chatui`。
- 课程 30 联调顺序：先启动 A2A 服务端（8110），再启动 A2A 客户端（8111），在页面「客户端」页签提问。
- 课程 31 语音助手使用 `fun-asr-realtime` 识别、`qwen-audio-3.1-tts-flash`（框架版）/ `cosyvoice-v3-flash`（SDK 版）合成，需要 `AI_DASHSCOPE_API_KEY`。
- 多个模块默认打开 `org.springframework.ai.chat.client.advisor: DEBUG`，会打印完整提示词；生产环境请改为 `INFO`。

---

## 接口验证

每个后端模块根目录都提供 `api.http`，可直接在 IntelliJ IDEA HTTP Client 或 VS Code REST Client 中执行。

推荐验证顺序：

1. **基础能力**：课程 1 → 2 → 3
2. **会话与工具**：课程 4 → 5 → 6 → 7
3. **MCP**：课程 8-2 → 8-3 / 8-1
4. **向量与技能**：课程 9 → 10
5. **Milvus RAG**：课程 11 的 `stats` → `collection/schema` → `documents/seed` → `search` → `rag/chat`
6. **百炼应用**：课程 14 的 `/bailian/agent/meta` → `/prompt` → `POST /stream`
7. **长文档**：`/bailian/document/analyze`（上传）或 `/analyze-url`（URL）
8. **云端知识库**：`POST /bailian/knowledge/import` → `POST /bailian/knowledge/generate`

课程 11 额外提供 Collection 管理接口：

| 方法 | 路径 | 说明 |
|---|---|---|
| GET | `/milvus/collection/schema` | 查看字段、索引、load 状态 |
| POST | `/milvus/collection` | 显式建表（Schema + 索引 + load） |
| DELETE | `/milvus/collection` | 删除集合（不可恢复） |

---

## 支持项目

开源不易，如果这个项目帮你少走了一点弯路，欢迎点个 ⭐ Star，这是对作者持续更新的最大鼓励。

---

## License

本项目采用 [Apache License 2.0](LICENSE) 授权。

Spring、Spring Boot、Spring AI、Spring AI Alibaba、Alibaba Cloud、Milvus、Vue 等名称和商标归各自所有者所有。本项目为个人学习示例，与上述公司/项目无官方隶属关系。
