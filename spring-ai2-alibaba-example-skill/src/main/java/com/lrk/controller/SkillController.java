package com.lrk.controller;

import com.alibaba.cloud.ai.graph.skills.SkillMetadata;
import com.alibaba.cloud.ai.graph.skills.SpringAiSkillAdvisor;
import com.alibaba.cloud.ai.graph.skills.registry.SkillRegistry;
import com.lrk.model.SkillDetail;
import com.lrk.model.SkillSummary;
import jakarta.annotation.Resource;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import reactor.core.publisher.Flux;

import java.io.IOException;
import java.util.List;

/**
 * 课程10：技能清单、技能正文、技能提示词与技能对话
 *
 * <p>前四个接口只读注册中心、不调用模型，可在未配置密钥时直接验证技能加载结果。
 */
@RestController
@RequestMapping("/skill")
public class SkillController {

    @Resource
    private SkillRegistry skillRegistry;
    @Resource
    private ChatClient skillChatClient;
    @Resource
    private ChatClient plainChatClient;

    /**
     * 技能清单：只有名称、描述、目录，对应“渐进式披露”第一层
     */
    @GetMapping("/list")
    public List<SkillSummary> list() {
        // 每次读取前 reload：改完 SKILL.md 立刻生效，不用重启（Advisor 在每次对话前也会 reload）
        skillRegistry.reload();

        return skillRegistry.listAll().stream().map(SkillSummary::of).toList();
    }

    /**
     * 技能正文：等价于模型调用 read_skill 后拿到的内容（已去掉 frontmatter）
     */
    @GetMapping("/detail")
    public SkillDetail detail(String name) {
        skillRegistry.reload();
        SkillMetadata metadata = skillRegistry.get(name).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "技能不存在: " + name));
        try {
            String content = skillRegistry.readSkillContent(name);
            return new SkillDetail(metadata.getName(), metadata.getDescription(), metadata.getSkillPath(), content.length(), content);
        } catch (IOException e) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "技能读取失败: " + e.getMessage());
        }
    }

    /**
     * 技能检索：按名称、描述、目录模糊匹配，等价于模型调用 search_skills
     */
    @GetMapping("/search")
    public List<SkillSummary> search(String query) {
        skillRegistry.reload();
        return skillRegistry.search(query).stream().map(SkillSummary::of).toList();
    }

    /**
     * 实际注入系统提示的技能清单文本：用来对照“模型看到的到底是什么”
     */
    @GetMapping("/prompt")
    public String prompt() {
        skillRegistry.reload();
        return SpringAiSkillAdvisor.buildSkillsPrompt(skillRegistry.listAll(), skillRegistry, skillRegistry.getSystemPromptTemplate());
    }

    /**
     * 带技能对话：模型先看清单，命中的技能再调 read_skill 读取正文
     */
    @GetMapping("/chat")
    public String chat(String question) {
        return skillChatClient.prompt().user(question).call().content();
    }

    /**
     * 带技能流式对话：可观察到“想用技能 → 读取正文 → 按技能格式作答”的过程
     */
    @GetMapping(value = "/chat/stream", produces = "text/event-stream;charset=UTF-8")
    public Flux<String> chatStream(String question) {
        return skillChatClient.prompt().user(question).stream().content();
    }

    /**
     * 对照组：没有技能清单与技能工具，用来对比同一提问的回答差异
     */
    @GetMapping("/chat/plain")
    public String plain(String question) {
        return plainChatClient.prompt().user(question).call().content();
    }
}
