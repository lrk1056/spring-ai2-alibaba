# 课程10：Skill 技能学习笔记

## 1. 课程目标与知识点

- **Skill（技能）**：把「某类任务的固定做法」写成 `SKILL.md`，模型平时只知道它存在，需要时才读全文。本质是**把提示词工程从代码里搬到可维护的文件里**。
- **SKILL.md 结构**：YAML frontmatter（`name` + `description`）+ Markdown 正文（操作流程、输出格式、注意事项）。同目录可放 `references/`、`scripts/` 等辅助文件，正文里用相对路径引用。
- **SkillRegistry**：技能注册中心。启动时扫描目录、解析 frontmatter，对外只暴露 `SkillMetadata`（名称、描述、目录），正文按需读取。
- **渐进式披露（Progressive Disclosure）**：分三层，只有上一层命中才进入下一层：
  1. 系统提示里的**技能清单**（name + description + 目录）；
  2. 模型调用 `read_skill` 读取的 **SKILL.md 正文**；
  3. 正文里引用的**辅助文件**（模板、脚本、参考资料）。
- **SpringAiSkillAdvisor**：ChatClient 侧的 Advisor，在每次请求前调用 `registry.reload()` 并把技能清单拼进 SystemMessage。它**只改提示词，不注册工具**。
- **技能工具**：`read_skill` / `search_skills` / `disable_skill`（`spring-ai-alibaba-agent-framework`），需要显式挂到 ChatClient 上，否则模型收到“请调用 read_skill”的指令却无工具可用。
- **两种注册中心**：`FileSystemSkillRegistry`（文件系统目录，改完即生效）与 `ClasspathSkillRegistry`（classpath 资源，随包发布）。本课程用前者。

## 2. 依赖与版本

| 依赖 | 作用 |
|---|---|
| `spring-boot-starter-webmvc` 4.2.0 | Web MVC（Boot 4 中 starter 名为 webmvc，由根 POM 统一引入） |
| `com.alibaba.cloud.ai:spring-ai-alibaba-starter-dashscope` 2.1.0.1 | 自动装配 `DashScopeChatModel` |
| `com.alibaba.cloud.ai:spring-ai-alibaba-graph-core` 2.1.0.1 | 提供 `SkillRegistry`、`FileSystemSkillRegistry`、`SpringAiSkillAdvisor`、`SkillMetadata` |
| `com.alibaba.cloud.ai:spring-ai-alibaba-agent-framework` 2.1.0.1 | 提供 `ReadSkillTool` / `SearchSkillsTool` / `DisableSkillTool` 三个技能工具 |

两个 Alibaba 构件都由根 POM 的 `spring-ai-alibaba-bom` 锁版本，子模块只写 `artifactId`。核对实际解析版本：

```
com.alibaba.cloud.ai:spring-ai-alibaba-graph-core:jar:2.1.0.1
com.alibaba.cloud.ai:spring-ai-alibaba-agent-framework:jar:2.1.0.1
```

## 3. 配置逐项讲解

```yaml
spring:
  application:
    name: spring-ai2-alibaba-example-skill
  ai:
    dashscope:
      api-key: ${AI_DASHSCOPE_API_KEY}     # 只从环境变量读，禁止硬编码
      chat:
        model: qwen-plus                   # 默认模型即 qwen-plus，显式声明便于对照
server:
  port: 8092

# 技能目录：相对模块根目录，改完 SKILL.md 无需重启（Advisor 每次请求都会 reload）
skill:
  project-dir: ${SKILL_PROJECT_DIR:./skills}

logging:
  level:
    com.alibaba.cloud.ai.graph.skills: DEBUG   # 打开后可看到清单注入过程
```

- `skill.project-dir` 是自定义配置项，不是框架属性：注册中心需要知道技能放在哪，所以由我们注入目录，并留了 `SKILL_PROJECT_DIR` 环境变量作为覆盖入口。
- 目录用相对路径 `./skills`，意味着**在模块根目录启动**（`mvn spring-boot:run` 或 `java -jar target/xxx.jar` 都在模块目录下执行）。换目录启动时要显式传 `--skill.project-dir=/abs/path/to/skills`。
- 8592/8092 这类端口沿用课程编号规则：第 10 课 8092，前端代理前缀 `/api/class10`。

## 4. 核心代码讲解

目录结构：

```
spring-ai2-alibaba-example-skill/
├── skills/                        # 技能目录（文件系统，不进 jar）
│   ├── code-review/SKILL.md
│   ├── sql-tuning/SKILL.md
│   └── release-notes/
│       ├── SKILL.md
│       └── references/release-template.md
├── src/main/java/com/lrk/
│   ├── SkillApplication.java
│   ├── config/SkillConfig.java
│   ├── controller/SkillController.java
│   └── model/SkillSummary.java、SkillDetail.java
├── src/main/resources/application.yaml
└── api.http
```

- `config/SkillConfig.java`
  - `skillRegistry()`：`FileSystemSkillRegistry.builder().projectSkillsDirectory(dir).autoLoad(true).build()`。`autoLoad=true` 表示容器启动即加载，启动后立刻能列出技能。
  - `skillChatClient()`：`ChatClient.builder(chatModel)` + `defaultSystem(...)` + `defaultAdvisors(SpringAiSkillAdvisor...)` + `defaultTools(read_skill, search_skills, disable_skill)`。
  - `plainChatClient()`：同样的模型与基础系统提示，但**不挂 Advisor、不挂技能工具**，作为对照组。
- `controller/SkillController.java`：7 个接口，全部中文注释。
  - `GET /skill/list`：技能清单（只含 name / description / path），每次请求前 `reload()`。
  - `GET /skill/detail?name=`：SKILL.md 正文，等价于模型调用 `read_skill` 的结果。
  - `GET /skill/search?query=`：按名称/描述/目录模糊检索，等价于 `search_skills`。
  - `GET /skill/prompt`：把 Advisor 注入的技能清单文本直接打印出来，用于对照“模型到底看到了什么”。
  - `GET /skill/chat?question=`：带技能的同步对话。
  - `GET /skill/chat/stream?question=`：带技能的 SSE 流式对话。
  - `GET /skill/chat/plain?question=`：无技能对照组。
- `skills/*/SKILL.md`：三个技能分别覆盖“代码审查”“SQL 调优”“发布说明”，都要求固定输出结构，方便肉眼判断技能是否真的生效。

## 5. 知识点详解

### 5.1 核心类型

| 类型 | 所属包 | 作用与使用场景 | 常用方法/构造参数 |
|---|---|---|---|
| `SkillRegistry` | `com.alibaba.cloud.ai.graph.skills.registry` | 技能注册中心接口 | `listAll()`、`get(name)`、`search(keyword)`、`size()`、`reload()`、`readSkillContent(name)` |
| `SkillMetadata` | `com.alibaba.cloud.ai.graph.skills` | 单条技能元数据（清单层） | `getName()`、`getDescription()`、`getSkillPath()`、`getSource()` |
| `FileSystemSkillRegistry` | `.registry.filesystem` | 文件系统实现，支持用户级 + 项目级目录 | `builder().projectSkillsDirectory(dir).userSkillsDirectory(dir).autoLoad(true).build()` |
| `ClasspathSkillRegistry` | `.registry.classpath` | classpath 实现，随 jar 发布 | `builder().classpathPath("skills").autoLoad(true).build()` |
| `SpringAiSkillAdvisor` | `.skills` | ChatClient Advisor，注入技能清单 | `builder().skillRegistry(registry).build()` |
| `ReadSkillTool` | `.agent.hook.skills` | 读取 SKILL.md 正文 | `createReadSkillToolCallback(registry, ReadSkillTool.DESCRIPTION)` |
| `SearchSkillsTool` | `.agent.hook.skills` | 检索技能 | `createSearchSkillsToolCallback(registry, SearchSkillsTool.DESCRIPTION)` |
| `DisableSkillTool` | `.agent.hook.skills` | 本次会话停用某个技能 | `createDisableSkillToolCallback(registry, DisableSkillTool.DESCRIPTION)` |

### 5.2 方法/参数

| 方法/参数 | 说明 |
|---|---|
| `projectSkillsDirectory(dir)` | 项目级技能目录，同名技能覆盖用户级；本课程只用这一级 |
| `autoLoad(true)` | 容器启动即加载清单；为 `false` 时首次使用才扫描 |
| `reload()` | `synchronized` 重新扫描目录并重建清单，是热更新的入口 |
| `readSkillContent(name)` | 读取正文并**去掉 frontmatter**，返回纯 Markdown；文件不存在抛 `IOException` |
| `listAll()` | 按名称排序返回全部元数据；正文不加载 |
| `buildSkillsPrompt(list, registry, template)` | 把清单渲染成系统提示文本，`/skill/prompt` 直接复用 |
| `read_skill(name)` | 模型侧工具：按名称读取正文；技能名是注册表 id，不是工具名 |
| `search_skills(keyword)` | 按名称/描述/目录模糊匹配，返回清单层信息 |
| `disable_skill(name)` | 在本次调用链里停用技能，避免反复命中不合适的技能 |

### 5.3 三层披露的实测数据

| 层次 | 内容 | 本工程实测 |
|---|---|---|
| 第一层：系统提示 | 3 个技能的 name + description + 目录 | 3922 字符（含框架固定说明） |
| 第二层：SKILL.md | `code-review` 972 字符、`sql-tuning` 894 字符、`release-notes` 648 字符 | 命中一个才读一个 |
| 第三层：辅助文件 | `release-notes/references/release-template.md` | 只有模型主动读路径时才进入上下文 |

清单随**技能数量**线性增长，正文只在**命中技能**时才占用上下文——这就是“技能可以堆很多，但不会把上下文撑爆”的原因。

### 5.4 技能文件写法

```markdown
---
name: code-review          # 必须匹配 ^[a-z0-9]+(-[a-z0-9]+)*$，中文或下划线会加载失败
description: 一句话说明「做什么 + 什么时候用」，模型靠它决定是否读取正文
---

# 代码审查技能
## 何时使用
## 执行流程
## 输出格式
## 注意事项
```

- `description` 是**唯一的路由依据**：写清触发场景（“当用户提交代码片段或要求 review 时使用”）比堆关键词更有效。
- 正文要写成“模型能照着做”的步骤 + 固定输出模板，否则模型读完仍然自由发挥，技能就退化成一段普通提示词。
- 辅助文件放在技能目录下，正文里写相对路径；模型读的时候要用**绝对路径**（系统提示里会给出技能目录）。

## 6. 过程问题与解决

| 现象 | 原因 | 解决 |
|---|---|---|
| `java -jar` 启动后 `/skill/list` 返回 `[]`，日志无任何告警 | `ClasspathSkillRegistry` 通过 `getResource("skills")` 定位目录，Spring Boot fat jar 里资源在 `BOOT-INF/classes` 的嵌套 jar 中，扫不到子目录，静默得到空清单 | 换成 `FileSystemSkillRegistry`，技能放在模块根的 `skills/` 目录，jar 运行也正常 |
| 挂了 Advisor 后模型仍不按技能回答 | `SpringAiSkillAdvisor.before()` 只往 SystemMessage 追加清单，**不会注册工具**；没有 `read_skill` 时模型无法读取正文 | 显式 `defaultTools(read_skill, search_skills, disable_skill)` 三个技能工具 |
| 改完 SKILL.md 前端点「重新加载」仍显示旧描述 | 清单元数据是 `reload()` 时的快照，读接口原本不触发重载 | `list` / `detail` / `search` / `prompt` 四个只读接口进入时先 `skillRegistry.reload()`；实测改描述后不重启即可读到新值 |
| 技能 `name` 用中文/下划线时加载不到 | 扫描器用正则 `^[a-z0-9]+(-[a-z0-9]+)*$` 校验 `name` | 技能名统一小写短横线；中文只放在 `description` 和正文里 |
| 正文里引用的模板文件“模型看不到” | 第三层不自动加载，只有模型主动按路径读取才可见 | 正文明确写“模板见 `references/xxx.md`，请先读取该文件”，系统提示会给出技能绝对目录 |
| 同一问题在“无技能对照”下回答更空泛 | 对照组没有清单，模型不知道有固定流程 | 这是预期差异，页面用两个按钮并排对比，不要求两者一致 |

## 7. 版本 API 差异知识库

本工程基于 `spring-ai-alibaba 2.1.0.1`，以下结论均来自 jar 反编译与运行实测，供升级时对照。

1. **技能能力拆在两个构件里**：注册中心、`SpringAiSkillAdvisor`、`SkillMetadata` 在 `spring-ai-alibaba-graph-core`；三个技能工具与 `SkillsAgentHook` 在 `spring-ai-alibaba-agent-framework`。只引其中一个会编译不过或缺工具。
2. **Advisor 与 Hook 是两条路径**：ChatClient 用 `SpringAiSkillAdvisor`；`ReactAgent` 用 `SkillsAgentHook`（其内部有 on-demand 工具集）。不要把 Hook 直接挂到 ChatClient 上。
3. **工具名不是技能名**：2.1 的系统提示明确写了“技能名是注册表标识符，不是工具名”，必须通过 `read_skill` 间接读取。旧版博客里出现的 `skills_list` / `skills_load_instructions` 属于另一套 on-demand 工具，本工程未启用。
4. **`readSkillContent` 会剥离 frontmatter**：返回的是正文，所以模型看不到 `name` / `description` 原文，这也是清单必须由 Advisor 注入的原因。
5. **`reload()` 是 `synchronized` 的**：目录扫描期间会阻塞并发请求，技能目录很大时不要在每次请求都调；本工程只有 3 个技能，代价可忽略。
6. **classpath 与 fat jar 的兼容性差异**：`ClasspathSkillRegistry` 在 IDE / `spring-boot:run`（exploded）下工作正常，打成 fat jar 后扫描为空且不报错。需要“随包发布”时要么保留 exploded 运行方式，要么自行把技能写到可访问的文件目录。
7. **`SkillMetadata.getSource()` 标识来源**：文件系统注册中心返回 `project`（`skills/` 下的技能），多级目录时可用于区分用户级 / 项目级。
8. **同名技能覆盖规则**：项目级目录覆盖用户级（`FileSystemSkillRegistry` 的两级目录），团队共享技能放用户级、项目专属放项目级，不要把同名技能放在同一级。

## 8. 避坑实践

- **先写 description，再写正文**：模型只看 description 决定读不读，description 写不清，正文再好也不会被用到。
- **一个技能只做一件事**：`code-review` 里不要顺带教 SQL 优化，否则命中率下降、正文变长，违背渐进式披露的初衷。
- **正文必须有固定输出格式**：用代码块给出 Markdown 模板（本工程三个技能都这么写），否则无法判断技能是否真的生效。
- **技能目录不要放进 `src/main/resources`**：classpath 扫描在 fat jar 下会静默失败；放模块根目录 + `skill.project-dir` 配置，jar 与 IDE 行为一致。
- **改完技能先看 `/skill/prompt`**：确认新 description 已进入清单，再看对话效果，能把“技能没生效”和“模型没遵守”区分开。
- **用对照组验证收益**：同一个问题分别打 `/skill/chat` 与 `/skill/chat/plain`，两者输出结构差别明显，才说明技能真的起了作用。
- **不要把密钥写进配置文件**：`spring.ai.dashscope.api-key` 只从 `AI_DASHSCOPE_API_KEY` 读取。
