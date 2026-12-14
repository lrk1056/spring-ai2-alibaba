package com.lrk.tools;

import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.mcp.annotation.McpTool;
import org.springframework.ai.mcp.annotation.McpToolParam;
import org.springframework.stereotype.Component;

/** 天气 MCP 工具：演示数据，不依赖真实气象接口 */
@Slf4j
@Component
public class WeatherMcpTools {

    /**
     * 根据城市名称查询模拟天气预报。
     * generateOutputSchema=true 让框架为返回值生成输出 schema，便于客户端理解返回结构。
     */
    @McpTool(
            name = "getWeatherForecast",
            description = "根据城市名称查询模拟天气预报（演示数据，非真实气象来源）",
            generateOutputSchema = true)
    public String getWeatherForecast(@McpToolParam(description = "城市名称，例如：北京、上海") String city) {
        log.info("MCP 工具 getWeatherForecast 被调用，city={}", city);
        return city + " 天气晴天 空气质量优。";
    }
}
