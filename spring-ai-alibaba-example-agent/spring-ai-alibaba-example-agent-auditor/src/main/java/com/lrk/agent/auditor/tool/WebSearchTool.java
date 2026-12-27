package com.lrk.agent.auditor.tool;

import lombok.extern.slf4j.Slf4j;
import java.util.Map;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/**
 * Tavily 联网搜索工具。
 * <p>
 * 未配置 TAVILY_API_KEY 时自动降级：返回明确提示，让审校 Agent 基于已有知识判断并标注未联网核验。
 */
@Component
@Slf4j
public class WebSearchTool {

    private static final String TAVILY_URL = "https://api.tavily.com/search";

    private final String apiKey;
    private final RestClient restClient;

    public WebSearchTool(@Value("${search.tavily.api-key:}") String apiKey, RestClient.Builder restClientBuilder) {
        this.apiKey = apiKey;
        this.restClient = restClientBuilder.build();
    }

    @Tool(name = "web_search", description = "使用 Tavily 联网搜索核实事实。参数是搜索关键词，返回搜索结果摘要列表")
    public String webSearch(@ToolParam(description = "搜索关键词") String query) {
        if (apiKey == null || apiKey.isBlank()) {
            log.warn("[Auditor] 未配置 TAVILY_API_KEY，联网搜索降级为不可用，query={}", query);
            return "未配置 Tavily 搜索密钥，无法联网核验。请基于已有知识进行判断，并在发现中注明「未联网核验」。";
        }
        log.info("[Auditor] 调用 Tavily 联网搜索，query={}", query);
        try {
            Map<?, ?> body = restClient.post()
                    .uri(TAVILY_URL)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("api_key", apiKey, "query", query, "max_results", 5))
                    .retrieve()
                    .body(Map.class);
            if (body == null || body.get("results") == null) {
                return "搜索没有返回结果";
            }
            StringBuilder sb = new StringBuilder();
            for (Object item : (Iterable<?>) body.get("results")) {
                Map<?, ?> result = (Map<?, ?>) item;
                sb.append("- 标题：").append(result.get("title"))
                        .append("\n  链接：").append(result.get("url"))
                        .append("\n  摘要：").append(result.get("content")).append("\n");
            }
            log.info("[Auditor] Tavily 搜索完成，query={}", query);
            return sb.isEmpty() ? "搜索没有返回结果" : sb.toString();
        } catch (Exception e) {
            log.error("[Auditor] Tavily 搜索失败：{}", e.getMessage(), e);
            return "联网搜索失败（已降级）：" + e.getMessage();
        }
    }
}
