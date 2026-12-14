package com.lrk.tools;

import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.mcp.annotation.McpClientCapability;
import org.springframework.ai.mcp.annotation.McpTool;
import org.springframework.ai.mcp.annotation.McpToolParam;
import org.springframework.stereotype.Component;

/** 计算器 MCP 工具：演示多参数与数值返回 */
@Slf4j
@Component
public class CalculatorMcpTools {

    @McpTool(name = "add", description = "计算两个数字之和", generateOutputSchema = true, requiredCapabilities = McpClientCapability.ELICITATION_FORM)
    public double add(@McpToolParam(description = "被加数") double a, @McpToolParam(description = "加数") double b) {
        log.info("MCP 工具 add 被调用，a={}, b={}", a, b);
        return a + b;
    }

    @McpTool(name = "subtract", description = "计算两个数字之差（a - b）", generateOutputSchema = true)
    public double subtract(@McpToolParam(description = "被减数") double a, @McpToolParam(description = "减数") double b) {
        log.info("MCP 工具 subtract 被调用，a={}, b={}", a, b);
        return a - b;
    }

    @McpTool(name = "multiply", description = "计算两个数字之积", generateOutputSchema = true)
    public double multiply(@McpToolParam(description = "乘数") double a, @McpToolParam(description = "乘数") double b) {
        log.info("MCP 工具 multiply 被调用，a={}, b={}", a, b);
        return a * b;
    }

    @McpTool(name = "divide", description = "计算两个数字之商（a / b），除数为 0 时返回错误说明", generateOutputSchema = true)
    public String divide(@McpToolParam(description = "被除数") double a, @McpToolParam(description = "除数，不能为 0") double b) {
        log.info("MCP 工具 divide 被调用，a={}, b={}", a, b);
        if (b == 0) {
            return "除数不能为 0";
        }
        return String.valueOf(a / b);
    }
}
