package com.lrk.controller;

import com.alibaba.fastjson2.JSON;
import com.lrk.model.ActorFilms;
import jakarta.annotation.Resource;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.prompt.PromptTemplate;
import org.springframework.ai.converter.BeanOutputConverter;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/**
 * 课程3：结构化输出演示。
 *
 * <p>共 5 个接口，覆盖从「框架自动转换」到「手动控制提示词 + 转换」的递进关系：
 * <ol>
 *   <li>/bean      —— call().entity(Class)，最简单；</li>
 *   <li>/list      —— call().entity(ParameterizedTypeReference)，解决泛型擦除；</li>
 *   <li>/map       —— 返回 Map，不定义 DTO 的场景；</li>
 *   <li>/converter —— StructuredOutputConverter + PromptTemplate 手动流程；</li>
 *   <li>/native    —— useProviderStructuredOutput()，走模型厂商原生 schema。</li>
 * </ol>
 */
@RestController
@RequestMapping("/structured")
public class StructuredOutputController {

    @Resource
    private ChatClient chatClient;

    /** 默认提问，方便直接点开 api.http 就能看到效果 */
    private static final String DEFAULT_TEXT = "列出一位知名演员及其代表作，用中文回答";

    /**
     * 1. 单个 Bean：entity(Class) 是最常用方式。
     * 框架内部会为 ActorFilms 生成 JSON Schema，附加到提示词，再把模型输出反序列化为对象。
     */
    @GetMapping("/bean")
    public ActorFilms bean(@RequestParam(defaultValue = DEFAULT_TEXT) String text) {
        return chatClient.prompt()
                .user(text)
                .call()
                .entity(ActorFilms.class);
    }

    /**
     * 2. 泛型列表：Java 泛型擦除后 List&lt;ActorFilms&gt; 与 List&lt;String&gt; 运行时类型相同，
     * 必须用 ParameterizedTypeReference 保留元素类型信息，框架才能生成正确的 schema。
     */
    @GetMapping("/list")
    public List<ActorFilms> list() {
        return chatClient.prompt()
                .user("生成2位演员及其代表作")
                .call()
                .entity(new ParameterizedTypeReference<List<ActorFilms>>() {
                });
    }

    /**
     * 3. Map：无需定义 DTO，适合字段名不固定的场景。
     * 同样使用 ParameterizedTypeReference 保留 Map 的键值泛型。
     */
    @GetMapping("/map")
    public Map<String, Object> map() {
        return chatClient.prompt()
                .user("用 JSON 返回中国的首都和人口，键分别为 capital 和 population，人口用数字")
                .call()
                .entity(new ParameterizedTypeReference<Map<String, Object>>() {
                });
    }

    /**
     * 4. 手动流程：StructuredOutputConverter + PromptTemplate。
     * 步骤：converter.getFormat() 生成格式说明 → 作为 {format} 占位符塞进模板 →
     * 模型输出文本 → converter.convert(text) 转对象。
     * 相比 entity() 的优势是可完全自定义提示词，且能复用同一个 converter 实例。
     */
    @GetMapping("/converter")
    public String converter(@RequestParam(defaultValue = DEFAULT_TEXT) String text) {
        BeanOutputConverter<ActorFilms> converter = new BeanOutputConverter<>(ActorFilms.class);
        String format = converter.getFormat();

        String template = """
                请根据用户输入提取演员及其代表作信息。
                用户输入：{text}

                {format}
                """;

        // render 会把 {text} 与 {format} 一次性替换；format 内容中的花括号不会被二次解析
        String prompt = new PromptTemplate(template)
                .render(Map.of("text", text, "format", format));

        String content = chatClient.prompt()
                .user(prompt)
                .call()
                .content();

        ActorFilms result = converter.convert(content);
        // 返回 JSON 字符串，便于观察转换后的真实对象结构
        return JSON.toJSONString(result);
    }

    /**
     * 5. 厂商原生结构化输出：useProviderStructuredOutput() 把 schema 作为模型原生参数下发，
     * validateSchema() 让框架在返回前做一次 schema 校验。
     * 注意：是否真正支持取决于 DashScope 模型与 Spring AI Alibaba 适配层，详见学习笔记。
     */
    @GetMapping("/native")
    public ActorFilms nativeSchema(@RequestParam(defaultValue = DEFAULT_TEXT) String text) {
        return chatClient.prompt()
                .user(text)
                .call()
                .entity(ActorFilms.class,
                        spec -> spec.useProviderStructuredOutput().validateSchema());
    }
}
