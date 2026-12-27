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
 * 文件读取工具：只允许读取沙箱目录内的文本文件。
 */
@Component
@Slf4j
public class FileReadTool {

    private final Path workspaceDir;

    public FileReadTool(@Value("${agent.workspace:./agent-workspace}") String workspaceDir) {
        this.workspaceDir = Paths.get(workspaceDir).toAbsolutePath().normalize();
    }

    @Tool(name = "read_file", description = "读取沙箱目录内的文本文件内容。参数是文件名（相对路径），例如 notes.txt")
    public String readFile(@ToolParam(description = "文件名（相对沙箱目录的路径）") String filename) {
        Path target = safeResolve(filename);
        if (target == null) {
            log.warn("[ReAct] 拒绝读取沙箱外文件：{}", filename);
            return "读取失败：只允许访问沙箱目录内的文件";
        }
        if (!Files.exists(target)) {
            log.info("[ReAct] 文件不存在：{}", target);
            return "读取失败：文件不存在 " + filename;
        }
        try {
            String content = Files.readString(target, StandardCharsets.UTF_8);
            log.info("[ReAct] 读取文件 {}，共 {} 字符", filename, content.length());
            return content;
        } catch (IOException e) {
            log.error("[ReAct] 读取文件 {} 失败", filename, e);
            return "读取失败：" + e.getMessage();
        }
    }

    private Path safeResolve(String filename) {
        if (filename == null || filename.isBlank()) {
            return null;
        }
        Path target = workspaceDir.resolve(filename).normalize();
        return target.startsWith(workspaceDir) ? target : null;
    }
}
