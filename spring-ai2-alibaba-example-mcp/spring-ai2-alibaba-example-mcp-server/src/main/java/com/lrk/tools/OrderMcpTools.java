package com.lrk.tools;

import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.mcp.annotation.McpTool;
import org.springframework.ai.mcp.annotation.McpToolParam;
import org.springframework.stereotype.Component;

/** 订单 MCP 工具：返回固定 JSON 字符串模拟查询，不查数据库 */
@Slf4j
@Component
public class OrderMcpTools {

    /** 根据订单号查询模拟订单信息，返回 JSON 字符串 */
    @McpTool(
            name = "queryOrder",
            description = "根据订单号查询模拟订单信息（演示数据，返回固定 JSON 字符串）",
            generateOutputSchema = true)
    public String queryOrder(@McpToolParam(description = "订单号，例如：ORDER-1001") String orderNo) {
        log.info("MCP 工具 queryOrder 被调用，orderNo={}", orderNo);
        return "{\"orderNo\":\"" + orderNo + "\",\"status\":\"PAID\",\"amount\":99.9,\"currency\":\"CNY\",\"items\":[\"Spring AI 实战课程\"]}";
    }
}
