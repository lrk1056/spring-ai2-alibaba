package com.lrk.agent.graph.tools;

import cn.hutool.core.util.StrUtil;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

/**
 * 字数统计工具：给 ReactAgent 提供一个可调用的工具，方便在 Mermaid 图里看到 agent ↔ tools 循环。
 */
@Component
@Slf4j
public class WordCountTool {

    @Tool(name = "word_count", description = "统计一段文本的字符数（不含空白字符）")
    public String wordCount(@ToolParam(description = "需要统计的文本") String text) {
        String content = StrUtil.blankToDefault(text, "");
        int count = content.replaceAll("\\s+", "").length();
        log.info("[Graph] 工具 word_count 被调用，字符数={}", count);
        return "字符数：" + count;
    }
}
