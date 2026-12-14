package com.lrk.controller;

import jakarta.annotation.Resource;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.prompt.PromptTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.util.StreamUtils;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

/** 课程2：系统/用户提示词、占位符替换、模板文件与风格对比 */
@RestController
@RequestMapping("/prompt")
public class PromptController {

    /** 带 defaultSystem（含 {voice} 占位符）的 ChatClient */
    @Resource(name = "chatClient")
    private ChatClient chatClient;

    /** 不带任何系统提示词的 ChatClient，作为对照 */
    @Resource(name = "plainChatClient")
    private ChatClient plainChatClient;

    /** classpath 下的中文模板文件，UTF-8 编码，含 {topic} 占位符 */
    @Value("classpath:/prompts/topic.st")
    private org.springframework.core.io.Resource topicTemplateResource;

    /**
     * 请求级系统提示词占位符替换。
     * .system(...) 会覆盖 Bean 上的 defaultSystem，最终只发送一条"你以{voice}风格回答"系统消息。
     */
    @GetMapping("/system")
    public String system(String question, String voice) {
        return chatClient.prompt()
                .system(s -> s.text("你以{voice}风格回答").param("voice", voice))
                .user(question)
                .call()
                .content();
    }

    /** 纯用户提示词对照：不设置任何 system，使用 plainChatClient */
    @GetMapping("/user")
    public String user(String question) {
        return plainChatClient.prompt()
                .user(question)
                .call()
                .content();
    }

    /** 模板文件：读取 classpath 模板 -> PromptTemplate 替换 {topic} -> 渲染文本作为 user 发送 */
    @GetMapping("/template")
    public String template(String topic) throws IOException {
        String templateText = StreamUtils.copyToString(topicTemplateResource.getInputStream(), StandardCharsets.UTF_8);
        PromptTemplate promptTemplate = new PromptTemplate(templateText);
        String rendered = promptTemplate.render(Map.<String, Object>of("topic", topic));
        return plainChatClient.prompt()
                .user(rendered)
                .call()
                .content();
    }

    /** 同一问题、两种系统提示词（简洁/啰嗦）的结果对比 */
    @GetMapping("/compare")
    public Map<String, String> compare(String question) {
        String concise = plainChatClient.prompt()
                .system("请用一句话简洁回答")
                .user(question)
                .call()
                .content();
        String verbose = plainChatClient.prompt()
                .system("请详细展开回答：先给结论，再分点说明，最后补充注意事项，至少 200 字")
                .user(question)
                .call()
                .content();

        Map<String, String> result = new LinkedHashMap<>();
        result.put("简洁", concise);
        result.put("啰嗦", verbose);
        return result;
    }
}
