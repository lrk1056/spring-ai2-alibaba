package com.lrk.agent.core.skills;

import lombok.extern.slf4j.Slf4j;
import com.alibaba.cloud.ai.graph.agent.ReactAgent;
import com.alibaba.cloud.ai.graph.agent.interceptor.skills.SkillsInterceptor;
import com.alibaba.cloud.ai.graph.skills.registry.SkillRegistry;
import com.alibaba.cloud.ai.graph.skills.registry.filesystem.FileSystemSkillRegistry;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;

import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 课程26：Skills 技能机制示例配置。
 * <p>
 * 技能以 SKILL.md 形式放在模块 root 的 skills/ 目录下；
 * SkillsInterceptor 在 onDemand=true 时把「技能清单」注入提示词，并提供 read_skill 工具按需读取完整内容。
 */
@Configuration
@Slf4j
public class SkillsAgentConfig {

    @Bean
    public SkillRegistry skillRegistry(@Value("${skill.project-dir:./skills}") String projectSkillsDir) {
        Path skillsDir = resolveSkillsDirectory(projectSkillsDir);
        if (Files.isDirectory(skillsDir)) {
            log.info("[Skills] 技能目录：{}", skillsDir);
        } else {
            log.warn("[Skills] 技能目录不存在：{}（可用 skill.project-dir 或 SKILL_PROJECT_DIR 指定）", skillsDir);
        }
        return FileSystemSkillRegistry.builder()
                .projectSkillsDirectory(skillsDir.toString())   // 技能目录
                .autoLoad(true) // 自动加载
                .build();
    }

    @Bean
    public ReactAgent skillsAgent(ChatModel chatModel, SkillRegistry skillRegistry) {
        // 技能拦截器
        SkillsInterceptor interceptor = SkillsInterceptor.builder()
                .skillRegistry(skillRegistry)
                .onDemand(true) // 按需技能，不强制拼接上下文
                .build();
        log.info("[Skills] 技能拦截器：{}", interceptor.getGroupedTools());
        log.info("[Skills] 技能拦截器：{}", interceptor.getTools());
        List<ToolCallback> tools = new ArrayList<>(interceptor.getTools());

        log.info("[Skills] 初始化 Skills Agent，按需技能工具数量：{}", tools.size());
        return ReactAgent.builder()
                .name("skillsAgent")
                .description("会按需加载并使用本地技能的 Agent")
                .instruction("""
                        你是一个中文智能助手，可以按需使用「技能」完成任务。
                        工作要求：
                        1. 系统提示中会列出可用技能清单；当用户请求匹配某个技能时，先调用 read_skill 读取完整技能说明。
                        2. 严格按技能说明的步骤完成任务。
                        3. 回答使用中文，简洁准确。
                        """)
                .model(chatModel)
                .tools(tools)
                .interceptors(interceptor)  // 技能拦截器
                .enableLogging(true)
                .build();
    }

    /**
     * 相对路径优先按模块根目录（由 class 所在位置反推）解析，兼容从仓库根目录启动的情况。
     */
    private Path resolveSkillsDirectory(String configured) {
        Path configuredPath = Paths.get(configured);
        if (configuredPath.isAbsolute()) {
            return configuredPath.normalize();
        }
        Path moduleRoot = moduleRoot();
        if (moduleRoot != null) {
            Path fromModule = moduleRoot.resolve(configuredPath).normalize();
            if (Files.isDirectory(fromModule)) {
                return fromModule;
            }
        }
        return configuredPath.toAbsolutePath().normalize();
    }

    private static Path moduleRoot() {
        try {
            Path base = Paths.get(SkillsAgentConfig.class.getProtectionDomain().getCodeSource().getLocation().toURI());
            // 运行期通常是 modules/xxx/target/classes 或 xxx.jar
            String name = base.getFileName() == null ? "" : base.getFileName().toString();
            if (name.equals("classes")) {
                return base.getParent().getParent();
            }
            // 运行期是 target/xxx.jar：模块根目录在 target 的上一级
            if (name.endsWith(".jar") && base.getParent() != null && "target".equals(base.getParent().getFileName() == null ? "" : base.getParent().getFileName().toString())) {
                return base.getParent().getParent();
            }
            return base.getParent();
        } catch (Exception e) {
            return null;
        }
    }
}
