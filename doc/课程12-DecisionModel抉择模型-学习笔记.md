# 课程12：DecisionModel 抉择模型

> 目标：用 Spring AI 的 `DecisionModel` 调用百炼 `decision-model`，一次请求同时完成
> **部门选择（choice）**、**是否升级（noul）**、**严重程度评分（score）** 三类判断。

---

## 1. DecisionModel 是什么

`ChatModel` 面向开放式对话，输出是一段自然语言；如果业务只想要“选哪个部门 / 是否升级 / 打几分”，
再让大模型输出 JSON 再解析，会增加提示词、解析和容错成本。

`DecisionModel` 是 Spring AI 2.1 提供的“短决策”接口：

- 一次调用可以携带多个问题；
- 每个问题有明确的类型：选择题、是非题、评分题；
- 返回值直接是结构化答案和概率，不需要自己解析 JSON；
- 适合工单分流、内容审核、意向判断、风险打分、Agent 路由等场景。

DecisionModel 与 ChatModel 的对比：

| 维度 | ChatModel | DecisionModel |
|---|---|---|
| 输入 | 消息 / 提示词 | 一段输入 + 多个问题 |
| 输出 | 自然语言 | 每个问题的答案 + 概率 |
| 适合 | 问答、写作、总结 | 分类、是否、评分、路由 |
| 解析成本 | 需要约束和解析 | 框架直接返回类型化答案 |

---

## 2. 百炼 decision-model 的调用方式

百炼的决策模型使用 **System One 协议**，不是普通的 `/chat/completions`：

```text
POST https://{WorkspaceId}.cn-beijing.maas.aliyuncs.com/compatible-mode/v1/systemone
```

关键点：

1. 必须使用**业务空间网关**，不能直接用 `dashscope.aliyuncs.com` 的通用地址；
2. 模型名为 `decision-model`；
3. Spring AI 对应实现是 `spring-ai-systemone` 中的 `SystemOneDecisionModel`；
4. `SystemOneClient` 的 `baseUrl` 配到 `/compatible-mode`，客户端会自动拼接 `/v1/systemone`。

官方 API 文档：<https://help.aliyun.com/zh/model-studio/decision-model-api>

---

## 3. 依赖与配置

### 3.1 Maven 依赖

本课程模块为了展示底层装配过程，只引入 `spring-ai-systemone`：

```xml
<dependency>
    <groupId>org.springframework.ai</groupId>
    <artifactId>spring-ai-systemone</artifactId>
</dependency>
```

版本由根项目的 Spring AI BOM 统一管理（2.1.0）。

> 如果希望使用 Spring Boot 自动装配，可以改用
> `spring-ai-starter-model-systemone`，具体见 4.2 节。

### 3.2 配置

`spring-ai2-alibaba-example-decision/src/main/resources/application.yaml`：

```yaml
server:
  port: 8094

spring:
  ai:
    alibaba:
      decision:
        api-key: ${AI_DASHSCOPE_API_KEY:}
        base-url: ${AI_DASHSCOPE_DECISION_BASE_URL:https://YOUR_WORKSPACE_ID.cn-beijing.maas.aliyuncs.com/compatible-mode}
        model: decision-model
        timeout: 30s
```

启动前设置：

```bash
export AI_DASHSCOPE_API_KEY=sk-你的百炼Key
export AI_DASHSCOPE_DECISION_BASE_URL=https://你的WorkspaceId.cn-beijing.maas.aliyuncs.com/compatible-mode
```

> `api-key` 使用 `Supplier` 注入，所以没有 Key 时应用仍能启动；只有真正调用
> `/decision/triage` 时才返回 503 和配置提示。这样前端可以先打开页面查看说明。

---

## 4. DecisionModel 的两种装配方式

DecisionModel 可以手动创建，也可以交给 Spring Boot 自动配置。本示例采用手动方式，
便于把 Workspace 地址、超时和“无 Key 启动”讲清楚；标准生产项目通常更适合自动装配。

### 4.1 手动装配（本示例）

```java
@Configuration
@EnableConfigurationProperties(DecisionProperties.class)
public class DecisionConfig {

    @Bean
    public DecisionModel decisionModel(DecisionProperties properties) {
        SystemOneClient client = SystemOneClient.builder()
                .apiKey(properties::getApiKey)
                .baseUrl(properties.getBaseUrl())
                .defaultModel(properties.getModel())
                .timeout(properties.getTimeout())
                .build();

        return SystemOneDecisionModel.builder(client).build();
    }
}
```

这里没有使用 `ChatClient`，因为 DecisionModel 是独立接口；它的底层仍然是 HTTP 模型调用，
但请求体和响应体都围绕“问题 / 答案”设计。

`apiKey(properties::getApiKey)` 传入的是 `Supplier`，不是固定字符串。这样即使没有配置 Key，
应用也能启动；只有调用 `/decision/triage` 时才会返回 503 和配置提示。

### 4.2 自动装配（可选）

可以。Spring AI 2.1 已经提供了 SystemOne 的 Starter 和自动配置：

```xml
<dependency>
    <groupId>org.springframework.ai</groupId>
    <artifactId>spring-ai-starter-model-systemone</artifactId>
</dependency>
```

它包含 `spring-ai-autoconfigure-model-systemone` 和 `spring-ai-systemone`，
自动配置类为：

```text
org.springframework.ai.model.systemone.autoconfigure.SystemOneDecisionAutoConfiguration
```

对应配置：

```yaml
spring:
  ai:
    # 显式指定决策模型使用 systemone，避免同时引入其他 DecisionModel 时冲突
    model:
      decision: systemone
    systemone:
      api-key: ${AI_DASHSCOPE_API_KEY}
      base-url: ${AI_DASHSCOPE_DECISION_BASE_URL}
      timeout: 30s
      decision:
        model: decision-model
```

配置项说明：

| 配置项 | 说明 |
|---|---|
| `spring.ai.model.decision` | 选择 DecisionModel 提供商；`systemone` 对应本课实现，默认 `matchIfMissing=true` |
| `spring.ai.systemone.api-key` | 百炼 API Key；自动配置创建客户端时要求非空 |
| `spring.ai.systemone.base-url` | 只配到 `/compatible-mode`，客户端自动拼接 `/v1/systemone` |
| `spring.ai.systemone.timeout` | 单次请求读取超时 |
| `spring.ai.systemone.decision.model` | 决策模型名，本课为 `decision-model` |

自动配置会创建两个 Bean：

1. `SystemOneClient`：读取连接配置、超时和重试策略；
2. `SystemOneDecisionModel`：实现 `DecisionModel`，读取 `decision.model`。

两者都带有 `@ConditionalOnMissingBean`：应用自己提供同类型 Bean 时，自动配置会回退。
应用提供 `SystemOneClient` 时，即使没有 Key，也可以由这个自定义客户端完成鉴权。

#### 自动装配的关键边界

自动装配默认要求**启动时就能拿到 API Key**：

- `SystemOneClient` 上有 `@ConditionalOnProperty(prefix = "spring.ai.systemone", name = "api-key")`；
- 属性存在但为空时，创建客户端会执行 `Assert.state(StringUtils.hasText(apiKey), ...)`，启动失败；
- 属性不存在且应用没有自定义 `SystemOneClient` 时，`SystemOneDecisionModel` 也会在启动阶段报错。

因此，自动装配更适合“配置齐全再启动”的生产环境；本课程为了让前端在未配置 Key 时也能先打开页面，
保留了 4.1 的手动装配。

#### 不要同时保留两套装配

如果保留本示例的 `DecisionConfig`，再引入 Starter，容器里会同时出现：

- 手写的 `DecisionModel` Bean；
- 自动配置的 `SystemOneDecisionModel` Bean。

两者都实现 `DecisionModel`，注入时会产生歧义。正确做法是二选一：

1. 删除 `DecisionConfig` 和 `DecisionProperties`，完全使用 Starter；或
2. 保留手动配置，不引入 Starter，或排除 `SystemOneDecisionAutoConfiguration`。

> 注意：只定义一个 `DecisionModel` 类型的 Bean 并不会让自动配置回退，因为它的
> `@ConditionalOnMissingBean` 检查的是 `SystemOneDecisionModel` 类型本身。

#### 两种方式对比

| 维度 | 手动装配 | 自动装配 |
|---|---|---|
| 无 Key 启动 | 可以 | 默认不可以 |
| 配置量 | 较多 | 较少 |
| 自定义 RestClient / 重试 | 自己控制 | 自动继承应用配置 |
| 适合场景 | 教学、特殊网关、需要延迟校验 | 标准生产项目 |

> 本节依据 Spring AI 2.1 的 `SystemOneDecisionAutoConfiguration` 源码整理；当前示例未启用 Starter，
> 因此没有对自动装配路径做启动验证。

---

## 5. 构造三个问题

`DecisionPrompt` 通过 `question(name, question)` 添加问题，name 必须在一次请求内唯一。

```java
DecisionPrompt prompt = DecisionPrompt.builder()
        .text("你是企业工单分诊助手，请阅读工单并完成判断。\n工单内容：\n" + content)
        .question("department", ChoiceQuestion.builder()
                .text("这张工单应由哪个部门优先处理？")
                .option("technical", "技术支持：登录、接口、部署、性能、故障")
                .option("billing", "计费与订单：支付、退款、发票、套餐")
                .option("account", "账号与权限：注册、认证、角色、封禁")
                .option("other", "其他：无法归入以上类别")
                .build())
        .question("escalate", YesNoQuestion.builder()
                .text("是否需要立即升级给人工值班？")
                .whenYes("涉及资损、安全、核心功能全面不可用，或用户明确要求人工")
                .whenNo("普通咨询、局部问题，可由一线或自助解决")
                .build())
        .question("severity", ScoreQuestion.builder()
                .text("请评估问题的严重程度：0 最轻，4 最重。")
                .level("咨询", "一般咨询，不影响业务")
                .level("轻微", "局部异常，有替代方案")
                .level("部分受阻", "部分功能不可用")
                .level("核心不可用", "核心流程中断")
                .level("资损或安全", "涉及资金损失、数据泄露或安全风险")
                .build())
        .build();
```

三类问题对应关系：

| Java 类型 | 协议类型 | 返回类型 | 本课用途 |
|---|---|---|---|
| `ChoiceQuestion` | `choice` | `ChoiceAnswer` | 选择处理部门 |
| `YesNoQuestion` | `noul` | `YesNoAnswer` | 是否升级人工 |
| `ScoreQuestion` | `score` | `ScoreAnswer` | 0～4 严重程度 |

---

## 6. 调用与读取答案

```java
DecisionResponse response = decisionModel.call(prompt);

ChoiceAnswer department = response.getChoice("department");
YesNoAnswer escalate = response.getYesNo("escalate");
ScoreAnswer severity = response.getScore("severity");

String dept = department.getValue();
double deptConfidence = department.getConfidence();
Map<String, Double> deptProbabilities = department.getProbabilities();

boolean needHuman = escalate.isYes();
double yesProbability = escalate.getProbability();

double score = severity.getValue();
int nearestLevel = severity.getNearestLevel();
List<Double> scoreProbabilities = severity.getProbabilities();
```

常用 getter：

- `ChoiceAnswer#getValue()`：命中的选项 key；
- `ChoiceAnswer#getProbabilities()`：所有选项的概率；
- `ChoiceAnswer#getRankedOptions()`：按概率排序的选项；
- `YesNoAnswer#isYes()` / `getProbability()`；
- `ScoreAnswer#getValue()`：连续分数；
- `ScoreAnswer#getNearestLevel()`：最接近的离散等级；
- `DecisionResponse#getMetadata().getModel()`：实际模型名。

---

## 7. 接口设计

| 方法 | 路径 | 说明 |
|---|---|---|
| GET | `/decision/meta` | 查看模型、配置状态、支持的题型 |
| GET | `/decision/sample` | 获取演示工单 |
| POST | `/decision/triage` | 执行一次决策 |

请求：

```json
{
  "ticketId": "T-2026-001",
  "content": "今天 10:20 开始，企业版控制台登录后一直提示 502，下午要给客户演示。"
}
```

响应结构（数值为示意，实际以模型返回为准）：

```json
{
  "ticketId": "T-2026-001",
  "model": "decision-model",
  "department": {
    "value": "technical",
    "label": "技术支持",
    "confidence": 0.96,
    "probabilities": {
      "technical": 0.96,
      "billing": 0.01,
      "account": 0.02,
      "other": 0.01
    },
    "rankedOptions": ["technical", "account", "billing", "other"]
  },
  "escalate": {
    "yes": true,
    "probability": 0.93
  },
  "severity": {
    "score": 3.1,
    "nearestLevel": 3,
    "label": "核心不可用",
    "confidence": 0.88,
    "probabilities": [0.01, 0.03, 0.12, 0.72, 0.12]
  },
  "latencyMs": 820
}
```

> 概率和分数只用于辅助排序，不应直接当作业务上的精确概率；关键业务建议设置阈值和人工复核。

---

## 8. 启动与验证

```bash
# 1. 构建
mvn -pl spring-ai2-alibaba-example-decision -am -DskipTests package

# 2. 配置 Key 与 Workspace 后启动
mvn -pl spring-ai2-alibaba-example-decision spring-boot:run

# 3. 健康检查（不调用模型）
curl http://localhost:8094/decision/meta

# 4. 执行决策
curl -X POST http://localhost:8094/decision/triage \
  -H 'Content-Type: application/json' \
  -d '{"ticketId":"T-1","content":"控制台登录 502，下午要演示"}'
```

也可以直接运行模块根目录的 `api.http`。

前端页面：<http://localhost:5173/class12>，Vite 会把 `/api/class12` 代理到 `8094`。

### 已验证内容

- 后端编译、打包通过；
- 无 Key 时应用可正常启动；
- `/decision/meta` 返回 `decision-model` 和 `ready=false`；
- `/decision/sample` 可返回示例工单；
- 未配置 Key 时 `/decision/triage` 返回 503 和明确提示；
- 用本地 System One 桩服务验证 `/decision/triage` 的请求/响应映射，HTTP 200，choice / noul / score 三类答案均正确解析；
- 课程截图展示了配置完成后的实际页面调用：`ready=true`，返回模型为 `decision-model`，三类答案和概率均正常渲染；
- 前端 `vue-tsc` 与 `vite build` 通过。

### 复测说明

课程截图来自已配置 API Key 与 Workspace 的开发环境；当前自动化运行环境未保存这两个值，
因此命令行与 CI 暂时不能重复真实调用。按上面的 curl 或 `api.http` 配置后即可复测。

---

## 9. 常见问题

### 9.1 返回 401 / 403

检查：

- `AI_DASHSCOPE_API_KEY` 是否是当前百炼账号的 Key；
- 该账号是否已开通决策模型；
- `base-url` 是否是当前账号的 Workspace 网关，而不是通用 DashScope 地址。

### 9.2 返回 404

`SystemOneClient` 会自动拼 `/v1/systemone`，`base-url` 只需要配到：

```text
https://{WorkspaceId}.cn-beijing.maas.aliyuncs.com/compatible-mode
```

不要再手工追加 `/v1/systemone`。

### 9.3 某个答案为空

模型可能拒绝回答或输出不完整。生产代码应检查 `null`，并把“答案缺失”作为可重试或转人工的情况。
本示例在 `DecisionService` 中统一抛出“未返回完整答案”。

### 9.4 为什么不用结构化输出

结构化输出仍然需要模型生成 JSON，再由框架反序列化；DecisionModel 把“问题定义”和“答案读取”
做成协议的一部分，更适合固定少量选项的短决策。复杂、开放式任务仍然应该用 ChatModel。

---

## 10. 小结

- `DecisionModel` 解决的是“让模型做选择，而不是写一段话”；
- 百炼 `decision-model` 通过 System One 协议调用，必须使用 Workspace 网关；
- 一次请求可以组合 `choice`、`noul`、`score`，显著减少往返和解析代码；
- 课程示例把三类问题放进同一个工单分诊场景，前端直接展示答案、概率和耗时。
