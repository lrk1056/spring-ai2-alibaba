package com.lrk.tools;

import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.stereotype.Component;

/**
 * 客户端本地工具：不经过 MCP Server，用于和 MCP 服务端工具做区分演示。
 *
 * <p>这里使用“查询客户端本地运行信息”而不是天气，避免和服务端
 * {@code getSecureWeather} 混淆；前端提问时可通过回答中的工具标识判断实际调用的是哪一个工具。
 */
@Slf4j
@Component
public class LocalClientTools {

    @Tool(name = "getLocalClientInfo", description = "查询 MCP 客户端本地运行环境信息（仅客户端本地工具，不经过 MCP Server）")
    public String getLocalClientInfo() {
        log.info("客户端本地工具 getLocalClientInfo 被调用");
        return "【客户端本地工具 getLocalClientInfo】操作系统：" + System.getProperty("os.name") + "，Java 版本：" + System.getProperty("java.version") + "（本地信息，未调用 MCP Server）";
    }
}
