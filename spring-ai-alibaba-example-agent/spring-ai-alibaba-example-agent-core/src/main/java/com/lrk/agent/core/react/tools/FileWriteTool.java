package com.lrk.agent.core.react.tools;

import lombok.extern.slf4j.Slf4j;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * 文件写入工具：把内容写入沙箱目录内的文本文件（目录不存在时自动创建）。
 */
@Component
@Slf4j
public class FileWriteTool {

    private final Path workspaceDir;

    public FileWriteTool(@Value("${agent.workspace:./agent-workspace}") String workspaceDir) {
        this.workspaceDir = Paths.get(workspaceDir).toAbsolutePath().normalize();
    }

    @Tool(name = "write_file", description = "把文本内容写入沙箱目录内的文件，覆盖已有内容。参数是文件名和文本内容")
    public String writeFile(@ToolParam(description = "文件名（相对沙箱目录的路径）") String filename,
                            @ToolParam(description = "要写入的文本内容") String content) {
        if (filename == null || filename.isBlank()) {
            return "写入失败：文件名不能为空";
        }
        Path target = workspaceDir.resolve(filename).normalize();
        if (!target.startsWith(workspaceDir)) {
            log.warn("[ReAct] 拒绝写入沙箱外文件：{}", filename);
            return "写入失败：只允许访问沙箱目录内的文件";
        }
        try {
            if (target.getParent() != null) {
                Files.createDirectories(target.getParent());
            }
            Files.writeString(target, content == null ? "" : content, StandardCharsets.UTF_8);
            log.info("[ReAct] 写入文件 {}，共 {} 字符", filename, content == null ? 0 : content.length());
            return "写入成功：" + target.getFileName();
        } catch (IOException e) {
            log.error("[ReAct] 写入文件 {} 失败", filename, e);
            return "写入失败：" + e.getMessage();
        }
    }
}
