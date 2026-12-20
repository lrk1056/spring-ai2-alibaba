package com.lrk.tools;

import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.function.FunctionToolCallback;
import org.springframework.stereotype.Component;

import java.util.function.Function;

/**
 * 计算器工具：用 FunctionToolCallback 把四个本地函数包装成 ToolCallback。
 * <p>
 * 这是"函数即工具"的最直接写法：builder(name, Function) + description + inputType，
 * 生成的 ToolCallback 由 AgentConfiguration 汇总后交给 ReactAgent。
 */
@Slf4j
@Component
public class CalculatorTool {

    public ToolCallback addTool() {
        return FunctionToolCallback.builder("add", (Function<AddRequest, Double>) request -> {
                    log.info("计算器：{} + {}", request.a(), request.b());
                    return request.a() + request.b();
                })
                .description("Add two numbers")
                .inputType(AddRequest.class)
                .build();
    }

    public ToolCallback subtractTool() {
        return FunctionToolCallback.builder("subtract", (Function<SubtractRequest, Double>) request -> {
                    log.info("计算器：{} - {}", request.a(), request.b());
                    return request.a() - request.b();
                })
                .description("Subtract two numbers")
                .inputType(SubtractRequest.class)
                .build();
    }

    public ToolCallback multiplyTool() {
        return FunctionToolCallback.builder("multiply", (Function<MultiplyRequest, Double>) request -> {
                    log.info("计算器：{} × {}", request.a(), request.b());
                    return request.a() * request.b();
                })
                .description("Multiply two numbers")
                .inputType(MultiplyRequest.class)
                .build();
    }

    public ToolCallback divideTool() {
        return FunctionToolCallback.builder("divide", (Function<DivideRequest, Double>) request -> {
                    if (request.b() == 0) {
                        throw new IllegalArgumentException("除数不能为 0");
                    }
                    log.info("计算器：{} ÷ {}", request.a(), request.b());
                    return request.a() / request.b();
                })
                .description("Divide two numbers")
                .inputType(DivideRequest.class)
                .build();
    }

    public record AddRequest(double a, double b) {
    }

    public record SubtractRequest(double a, double b) {
    }

    public record MultiplyRequest(double a, double b) {
    }

    public record DivideRequest(double a, double b) {
    }
}
