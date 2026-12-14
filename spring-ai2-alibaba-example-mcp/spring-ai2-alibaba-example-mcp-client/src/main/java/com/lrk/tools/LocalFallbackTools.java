package com.lrk.tools;

import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

/**
 * 本地降级工具：MCP Server 不可用时由模型改调这里的方法。
 *
 * <p>工具名刻意取 {@code getWeatherLocal}，与 MCP 工具 {@code getWeatherForecast} 不同名。
 * 一方面避免被 MCP 名称前缀生成规则改写后发生冲突（Spring AI 会给 MCP 工具加连接名前缀），
 * 另一方面便于在模型调用日志里一眼区分"远端 MCP"与"本地降级"。
 */
@Slf4j
@Component
public class LocalFallbackTools {

    /**
     * 本地模拟天气查询。真实项目中这里可以是内置缓存、兜底规则引擎或只读的本地数据。
     */
    @Tool(name = "getWeatherLocal",
            description = "根据城市名称查询本地内置的模拟天气（MCP 服务不可达时的降级方案，非实时数据）")
    public String getWeatherLocal(@ToolParam(description = "城市名称，例如：北京、上海") String city) {
        log.info("本地降级工具 getWeatherLocal 被调用，city={}", city);
        return city + " 天气多云，22℃（本地内置演示数据，非实时气象来源）。";
    }
}
