package com.lrk.config;

import com.alibaba.cloud.ai.dashscope.chat.DashScopeChatModel;
import com.alibaba.cloud.ai.graph.agent.hook.skills.DisableSkillTool;
import com.alibaba.cloud.ai.graph.agent.hook.skills.ReadSkillTool;
import com.alibaba.cloud.ai.graph.agent.hook.skills.SearchSkillsTool;
import com.alibaba.cloud.ai.graph.skills.SpringAiSkillAdvisor;
import com.alibaba.cloud.ai.graph.skills.registry.SkillRegistry;
import com.alibaba.cloud.ai.graph.skills.registry.filesystem.FileSystemSkillRegistry;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.beans.factory.annotation.Value;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

/**
 * 课程10：技能（Skill）相关 Bean 装配
 *
 * <p>技能的三层结构：
 * <ol>
 *   <li>SKILL.md 文件：YAML frontmatter 声明 name / description，正文是操作手册；</li>
 *   <li>SkillRegistry：扫描目录建立清单，只暴露名称与描述，正文不进入上下文；</li>
 *   <li>SpringAiSkillAdvisor + 技能工具：清单注入系统提示，模型按需调用 read_skill 读取正文。</li>
 * </ol>
 */
@Configuration
public class SkillConfig {

    private static final Logger log = LoggerFactory.getLogger(SkillConfig.class);

    @Value("${skill.project-dir:./skills}")
    private String projectSkillsDir;

    /**
     * 技能注册中心：扫描文件系统目录（默认模块下的 skills/）。
     * 选择文件系统而不是打包进 jar，一是改完 SKILL.md 不用重新构建，二是 Advisor 每次请求都会 reload。
     */
    @Bean
    public SkillRegistry skillRegistry() {
        Path skillsDir = resolveSkillsDirectory(projectSkillsDir);
        if (Files.isDirectory(skillsDir)) {
            log.info("技能目录: {}", skillsDir);
        } else {
            log.warn("技能目录不存在: {}（相对路径按模块根目录解析，可用 skill.project-dir 或 SKILL_PROJECT_DIR 覆盖）", skillsDir);
        }
        return FileSystemSkillRegistry.builder()
                .projectSkillsDirectory(skillsDir.toString())
                .autoLoad(true) // 自动加载
                .build();
    }

    /**
     * 相对路径按「模块根目录」解析，而不是进程工作目录。
     * IDE 常以仓库根目录启动（cwd 不含 skills/），若直接用 ./skills 扫描结果会是空清单。
     * 绝对路径（或 SKILL_PROJECT_DIR）原样使用。
     */
    private Path resolveSkillsDirectory(String configured) {
        Path configuredPath = Paths.get(configured);
        if (configuredPath.isAbsolute()) {
            return configuredPath.normalize();
        }
        Path moduleRoot = moduleRoot();
        Path fromModule = moduleRoot.resolve(configuredPath).normalize();
        if (Files.isDirectory(fromModule)) {
            return fromModule;
        }
        // 模块根目录推导失败时退回当前工作目录
        return configuredPath.toAbsolutePath().normalize();
    }

    /** target/classes（IDE 运行）或 target/xxx.jar（jar 运行）都能反推出模块根目录 */
    private static Path moduleRoot() {
        Path base = codeSourcePath();
        if (base == null) {
            return Paths.get(System.getProperty("user.dir"));
        }
        Path parent = base.getParent();
        if (parent != null && "target".equals(parent.getFileName().toString()) && parent.getParent() != null) {
            return parent.getParent();
        }
        return parent != null ? parent : base;
    }

    /**
     * 代码位置转成本地 Path。
     * Spring Boot 可执行 jar 的 code source 形如 jar:nested:/…/app.jar/!BOOT-INF/classes!/，
     * 直接 Paths.get(uri) 会得到 ZipPath（既不是默认文件系统，也无法 resolve 普通路径）。
     */
    private static Path codeSourcePath() {
        try {
            String raw = SkillConfig.class.getProtectionDomain().getCodeSource().getLocation().toString();
            for (String prefix : new String[]{"jar:", "nested:", "zip:"}) {
                while (raw.startsWith(prefix)) {
                    raw = raw.substring(prefix.length());
                }
            }
            int jarIndex = raw.indexOf(".jar");
            if (jarIndex > 0) {
                raw = raw.substring(0, jarIndex + 4);
            } else {
                int bang = raw.indexOf("!/");
                if (bang >= 0) {
                    raw = raw.substring(0, bang);
                }
            }
            return raw.startsWith("file:")
                    ? Paths.get(URI.create(raw)).toAbsolutePath()
                    : Paths.get(raw).toAbsolutePath();
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * 带技能能力的 ChatClient：
     * 1）SpringAiSkillAdvisor 在每次请求前把「技能清单」拼进系统提示（渐进式披露第一层）；
     * 2）read_skill / search_skills / disable_skill 让模型按需读取正文或检索、停用技能（第二层）。
     */
    @Bean
    public ChatClient skillChatClient(DashScopeChatModel chatModel, SkillRegistry skillRegistry) {
        return ChatClient.builder(chatModel)
                .defaultSystem("""
                        你是一名严谨的企业研发助手。
                        回答前先判断「技能清单」中是否有匹配的技能：命中时先读取技能正文，再严格按技能中的流程与输出格式作答；
                        未命中时直接回答，并说明本次未使用技能。
                        """)
                .defaultAdvisors(SpringAiSkillAdvisor.builder().skillRegistry(skillRegistry).build())
                .defaultTools(
                        ReadSkillTool.createReadSkillToolCallback(skillRegistry, ReadSkillTool.DESCRIPTION),
                        SearchSkillsTool.createSearchSkillsToolCallback(skillRegistry, SearchSkillsTool.DESCRIPTION),
                        DisableSkillTool.createDisableSkillToolCallback(skillRegistry, DisableSkillTool.DESCRIPTION))
                .build();
    }

    /**
     * 对照组：不挂技能 Advisor、不挂技能工具，用于观察“同样的提问为什么没走技能”。
     */
    @Bean
    public ChatClient plainChatClient(DashScopeChatModel chatModel) {
        return ChatClient.builder(chatModel)
                .defaultSystem("你是一名严谨的企业研发助手。")
                .build();
    }
}
