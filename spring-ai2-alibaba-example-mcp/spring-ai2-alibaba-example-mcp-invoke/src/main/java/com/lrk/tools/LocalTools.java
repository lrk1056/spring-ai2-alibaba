package com.lrk.tools;

import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

/** 本地 @Tool 工具：不依赖任何 MCP Server，演示模型直接调用本地方法 */
@Component
public class LocalTools {

    @Tool(description = "根据城市名称查询模拟天气（本地工具，非 MCP）")
    public String getLocalWeather(@ToolParam(description = "城市名称，例如：北京") String city) {
        return city + " 天气晴，26℃（本地工具）";
    }

}
