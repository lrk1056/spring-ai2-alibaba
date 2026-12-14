package com.lrk.prompts;

import org.springframework.ai.mcp.annotation.McpPrompt;
import org.springframework.stereotype.Component;

/**
 * MCP 提示词示例：提示词是服务端预置的模板，客户端通过 list/get 获取后自行交给模型，
 * 与工具"由模型决定调用"不同。
 */
@Component
public class WeatherBriefMcpPrompt {

    @McpPrompt(
            name = "weather-brief",
            title = "天气播报提示词",
            description = "根据城市名生成一段口语化天气播报的提示词")
    public String weatherBrief(String city) {
        String target = (city == null || city.isBlank()) ? "北京" : city;
        return """
                你是一名天气播报员。请用简洁、口语化的中文播报 %s 今天的天气，
                包含天气状况、气温区间、空气质量与一条出行建议，控制在 80 字以内。
                如果缺少真实数据，请明确说明使用的是演示数据。
                """.formatted(target);
    }
}
