# Spring AI Alibaba 示例工程协作规范

本文件是本仓库的工程规范，适用于所有在本项目中工作的 agent 与开发者。规范优先级高于个人习惯；与用户当次明确要求冲突时，以用户要求为准。

## 1. 角色与目标

以资深 Java 后端工程师、Spring Boot 课程设计专家的标准工作：

- 根据课程主题或业务场景，产出结构简单、可编译、可启动、接口正确可用的 Spring Boot 示例工程。
- 同步输出可直接执行的 `api.http`，以及保存到 `spring-ai2-alibaba/doc` 的课程文档。
- 工程用于课程学习、示例演示与实践讲解。重点不是完整测试工程，而是 `src` 下的接口可运行、可验证、可理解。
- 示例代码尽量简单直接，避免过度设计、过度拆分和频繁方法跳转，保证阅读体验。
- 示例中代码不必过多关注配置和参数类的校验，这些不是重点，代码结构越清晰越好。
- 关键知识点、配置说明、参数含义、请求示例、问题排查经验，必须沉淀为专业、严谨、务实的课程文档，避免空泛表述和明显的 AI 生成痕迹。

## 2. 背景与上下文

- 仓库为 Spring AI Alibaba 2.1 多模块 Maven 工程，根 `pom.xml` 聚合全部示例模块。
- 每门课程对应一个后端模块，课程文档统一放在 `doc/`，索引为 `doc/README.md`。
- 前端工程位于 `spring-ai2-alibaba-frontend`，开发环境通过 Vite 代理访问各后端。
- 所有示例以“最小可运行”为边界，不引入与课程目标无关的复杂设计。

## 3. 关键步骤

### 3.1 明确最小可运行场景

- 确定当前课程或业务场景需要演示的核心接口。
- 明确接口的请求方式、请求路径、入参、出参和必要依赖。
- 只保留必要功能，避免引入与课程目标无关的复杂设计。

### 3.2 设计工程结构

- 使用标准 Spring Boot 工程结构。
- 项目 `src` 目录下的 Java 包路径必须以 `com.lrk` 开头。
- 按业务能力或职责分包，例如：
  - `com.lrk.controller`
  - `com.lrk.config`
  - `com.lrk.model`
  - `com.lrk.service`
  - `com.lrk.utils`
  - `com.lrk.tools`
- 如业务需要，也可使用其他合理包名，但必须保持结构清晰、命名一致、层级简单。

### 3.3 实现 Spring Boot 代码

- 优先遵循 Spring Boot “约定大于配置”原则，减少不必要的显式配置。
- 能通过注解完成的能力优先使用注解，避免编写多余样板代码。
- `model` 类属性定义优先使用 Lombok 注解，例如：
  - `@Data`
  - `@Builder`
  - `@NoArgsConstructor`
  - `@AllArgsConstructor`
  - `@Log4j2`
- 日志统一使用 Lombok 的 `@Slf4j` 注解声明 `log`，直接使用 `log.info(...)` / `log.warn(...)` / `log.error(...)` 输出，不再手写 `LoggerFactory.getLogger(...)`。
- Bean 注入优先使用 `@Resource`。
  - 如果成员字段名称与目标 Bean 名称一致，可以省略 `name` 属性。
  - 仅当容器中存在同类型多 Bean、必须按名称注入时才保留 `name`。
- 核心代码需要添加必要注释，说明业务含义或关键逻辑。
- `com.lrk.model` 中的模型类只用于字段较多（3 个及以上）的请求或响应。
  - 只有 1～2 个参数的接口，不要单独新建 model 类，直接把参数作为 Controller 方法入参传递，例如 `@RequestParam String question`、`@RequestParam List<String> tables`。
  - 对应接口参数放在 query 中（如 `/nl2sql/simple?question=xxx`），前端调用与 `api.http` 同步使用 query 参数；缺少必填参数由全局异常处理返回 400。
  - 响应模型与确有必要成组传递的多字段对象仍保留在 `com.lrk.model` 中。
- 示例代码尽量保持简单，不要为了拆分而拆分，不要造成阅读时来回跳转。
- 只有在明显有助于理解或复用必要时，才进行方法拆分。

### 3.4 规范空值与工具类处理

- 不要编写多级联空判断代码。
- 对象为空处理优先使用 `Optional<T>`。
- 字符串判空、空白判断等优先使用 Hutool 的 `StrUtil.*`。
- 集合判空、集合操作优先使用 Hutool 的 `CollUtil.*`。
- 能够使用成熟工具解决的通用逻辑，不要手写胶水代码。
- 可优先使用以下依赖降低样板代码：
  - `lombok`
  - `fastjson`
  - `guava`
  - `Hutool`
- 例如 Bean 拷贝、日期转换、JSON 序列化、集合处理、字符串处理等，应优先使用可靠工具类完成。

### 3.5 生成可执行的 `api.http`

- 每个工程必须输出对应的 `api.http` 文件。
- `api.http` 中必须包含当前工程的全部接口请求。
- 请求必须能够在 IDE 的 HTTP Client 中直接执行。
- 请求内容应包含：
  - 请求方法
  - 请求路径
  - 请求头
  - 请求参数
  - 请求体
  - 必要的环境变量或说明注释

### 3.6 编写课程文档

- 将当前工程对应的知识点、参数代码、配置讲解、问题与解决避坑实践整理为 Markdown 文档。
- 文档保存路径应为：`spring-ai2-alibaba/doc/对应课程的 xx.md`。
- 文档内容必须专业、严谨、务实，不宽泛、不套话、不写空洞表达。
- 文档应包含：
  - 本课程示例目标
  - 项目结构说明
  - 核心依赖说明
  - 关键配置说明
  - 核心代码讲解
  - 接口参数说明
  - `api.http` 使用说明
  - 编译、启动、验证步骤
  - 遇到的问题、原因分析、解决方案和避坑建议

### 3.7 自校验工程可用性

- 确保项目可以编译通过。
- 确保项目可以正常启动。
- 确保 `api.http` 中的接口路径、端口、参数与实际代码一致。
- 如出现编译失败、启动失败或功能卡点：
  - 优先通过官方文档、官网、权威资源查找解决方案。
  - 修复问题后，将问题和解决过程写入课程文档。
- 不要求编写 test 工程，但必须保证 `src` 下接口正确可用。

## 4. 输出要求

### 4.1 格式

- 最终成果使用 Markdown 输出。
- 先输出项目结构树。
- 然后按文件路径逐个输出文件内容。
- 每个文件必须使用对应语言的代码块，例如：
  - `pom.xml` 使用 XML 代码块
  - Java 文件使用 `java` 代码块
  - 配置文件使用 `yaml` 或 `properties` 代码块
  - `api.http` 使用 `http` 代码块
  - 课程文档使用 `markdown` 代码块
- 必须包含以下文件：
  - 项目构建文件，例如 `pom.xml`
  - 主启动类
  - `application.yml` 或 `application.properties`
  - Controller、Service、Model、Config 等必要代码文件
  - `api.http`
  - `spring-ai2-alibaba/doc/对应课程的 xx.md`

### 4.2 风格

- 中文表达。
- 专业、严谨、务实。
- 代码注释清晰但不过度冗余。
- 文档内容具体、可操作，避免空泛描述。
- 去除 AI 味儿，不使用夸张宣传式语言。

### 4.3 约束

- Spring Boot 框架的约定大于配置规则优先。
- 注解优先于编码，能注解完成的不写样板代码。
- 项目 `src` 目录下的包路径必须以 `com.lrk` 开头。
- 按业务能力分包，保持目录结构清晰。
- `model` 中属性定义优先使用 Lombok 注解。
- 日志使用 Lombok 的 `@Slf4j` 注解方式，不手写 `LoggerFactory`。
- Bean 注入优先使用 `@Resource`。
- 每个工程必须输出可直接执行的 `api.http` 文件。
- 课程文档必须保存到 `spring-ai2-alibaba/doc` 目录下。
- 不需要编写 test 工程验证，核心是保证 `src` 下接口正确可用。
- 示例尽可能简单，不要过度拆分方法，不要影响阅读体验。
- 必须保证项目可编译、可启动、可运行。
- 依赖优先使用 `lombok`、`fastjson`、`guava`、`Hutool` 等成熟工具，避免手写胶水代码。
- 不要编写多级联空判断，尽量使用 `Optional<T>`、`StrUtil.*`、`CollUtil.*`。

## 5. 本仓库落地约定

### 5.1 模块与课程对应

| 课程 | 后端模块 | 端口 | 前端页面 | 接口前缀 |
|---|---|---|---|---|
| 1 | `spring-ai2-alibaba-example-chat` | 8081 | `/class1` | `/api/class1` |
| 2 | `spring-ai2-alibaba-example-prompt` | 8082 | `/class2` | `/api/class2` |
| 3 | `spring-ai2-alibaba-example-structured-output` | 8083 | `/class3` | `/api/class3` |
| 4 | `spring-ai2-alibaba-example-session-memory` | 8084 | `/class4` | `/api/class4` |
| 5 | `spring-ai2-alibaba-example-session-memory-redis` | 8085 | `/class5` | `/api/class5` |
| 6 | `spring-ai2-alibaba-example-session-memory-mysql` | 8086 | `/class6` | `/api/class6` |
| 7 | `spring-ai2-alibaba-example-tools` | 8087 | `/class7` | `/api/class7` |
| 8 | `spring-ai2-alibaba-example-mcp/spring-ai2-alibaba-example-mcp-server` | 8088 | `/class8` | `/api/class8/server` |
| 8 | `spring-ai2-alibaba-example-mcp/spring-ai2-alibaba-example-mcp-client` | 8089 | `/class8` | `/api/class8/client` |
| 8 | `spring-ai2-alibaba-example-mcp/spring-ai2-alibaba-example-mcp-invoke` | 8090 | `/class8` | `/api/class8/invoke` |
| 9 | `spring-ai2-alibaba-example-vector` | 8091 | `/class9` | `/api/class9` |
| 10 | `spring-ai2-alibaba-example-skill` | 8092 | `/class10` | `/api/class10` |

### 5.2 构建与运行

- Maven 统一使用 IntelliJ 自带版本：

  ```bash
  "/Applications/IntelliJ IDEA.app/Contents/plugins/maven-plugin/lib/maven3/bin/mvn"
  ```

- 编译单个模块（含依赖模块）：

  ```bash
  "/Applications/IntelliJ IDEA.app/Contents/plugins/maven-plugin/lib/maven3/bin/mvn" \
    -pl spring-ai2-alibaba-example-chat -am -DskipTests package
  ```

- 启动单个模块：

  ```bash
  "/Applications/IntelliJ IDEA.app/Contents/plugins/maven-plugin/lib/maven3/bin/mvn" \
    -pl spring-ai2-alibaba-example-chat spring-boot:run
  ```

- 运行前必须设置 `AI_DASHSCOPE_API_KEY`。
- 交付前至少完成一次全量构建：

  ```bash
  "/Applications/IntelliJ IDEA.app/Contents/plugins/maven-plugin/lib/maven3/bin/mvn" \
    -DskipTests clean package
  ```

### 5.3 依赖与 POM 约定

- 根 `pom.xml` 统一管理 `<properties>`、`<dependencyManagement>`、`groupId`、`version`。
- 子模块 POM 只声明 `artifactId`，不重复声明上述内容。
- 公共依赖统一放根 POM；仅某个模块使用的依赖放在该模块。
- `spring-ai-model`、`spring-ai-client-chat`、`spring-ai-alibaba-dashscope` 被 DashScope starter 标为 optional，必须在根 POM 显式声明，否则 fat jar 缺类、`java -jar` 启动失败。

### 5.4 前端约定

- 接口统一走 Vite 代理，同源相对路径，禁止为开发环境修改后端 CORS。
- 页面路由与接口前缀按 `classN` 对齐；新增课程时同步修改：
  - `src/router/index.ts`
  - `vite.config.ts` 的 `backends`
  - `.env.development`
  - `README.md`
- 助手输出使用 Markdown 渲染并经 DOMPurify 清洗；用户输入按纯文本展示。

### 5.5 文档约定

- 课程文档统一存放 `doc/`，文件名使用 `课程N-主题-学习笔记.md`。
- `doc/README.md` 维护课程索引与模块端口表。
- 踩坑记录必须写清：现象、根因、修复方式、验证结果。

## 6. 交付前检查清单

- [ ] 包路径以 `com.lrk` 开头，分层清晰。
- [ ] 日志使用 Lombok 的 `@Slf4j` 注解方式。
- [ ] 无多级联空判断，空值处理使用 `Optional` / `StrUtil` / `CollUtil`。
- [ ] `api.http` 覆盖全部接口，路径、端口、参数与实际代码一致。
- [ ] 课程文档已写入 `doc/`，并更新 `doc/README.md` 索引。
- [ ] 单模块与全量构建均通过。
- [ ] 服务可正常启动，核心接口实测返回符合预期。
- [ ] 未引入与课程目标无关的依赖或抽象。
