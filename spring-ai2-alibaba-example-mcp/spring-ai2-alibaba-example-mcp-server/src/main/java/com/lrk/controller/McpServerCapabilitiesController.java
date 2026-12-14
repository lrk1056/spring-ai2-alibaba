package com.lrk.controller;

import io.modelcontextprotocol.server.McpSyncServer;
import org.springframework.ai.mcp.annotation.McpPrompt;
import org.springframework.ai.mcp.annotation.McpResource;
import org.springframework.ai.mcp.annotation.McpTool;
import org.springframework.aop.support.AopUtils;
import org.springframework.context.ApplicationContext;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.lang.annotation.Annotation;
import java.lang.reflect.Method;
import java.lang.reflect.Parameter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/**
 * 把 MCP Server 自身的能力（工具/资源/提示词）以 REST 形态暴露出来，
 * 方便前端直接观察服务端注册了什么，而不必先起一个 MCP Client。
 *
 * <p>列表直接读 {@link McpSyncServer} 的注册表，返回与 MCP 协议一致的 schema；
 * 调用/读取/渲染则通过反射落到 {@code @McpTool/@McpResource/@McpPrompt} 所在 Bean 上。</p>
 */
@RestController
@RequestMapping("/server")
public class McpServerCapabilitiesController {

    private final McpSyncServer mcpSyncServer;
    private final ApplicationContext applicationContext;

    public McpServerCapabilitiesController(McpSyncServer mcpSyncServer, ApplicationContext applicationContext) {
        this.mcpSyncServer = mcpSyncServer;
        this.applicationContext = applicationContext;
    }

    @GetMapping("/tools")
    public Map<String, Object> tools() {
        return Map.of("tools", mcpSyncServer.listTools());
    }

    @GetMapping("/resources")
    public Map<String, Object> resources() {
        return Map.of("resources", mcpSyncServer.listResources());
    }

    @GetMapping("/prompts")
    public Map<String, Object> prompts() {
        return Map.of("prompts", mcpSyncServer.listPrompts());
    }

    @PostMapping("/tools/{name}")
    public Map<String, Object> callTool(@PathVariable String name, @RequestBody(required = false) Map<String, Object> arguments) throws Exception {
        Method method = findMethod(McpTool.class, name, McpTool::name);
        Object result = method.invoke(beanOf(method), bindArguments(method, arguments));
        return Map.of(
                "content", List.of(Map.of("type", "text", "text", String.valueOf(result))),
                "isError", false);
    }

    @GetMapping("/resources/read")
    public Map<String, Object> readResource(@RequestParam("uri") String uri) throws Exception {
        Method method = findMethod(McpResource.class, uri, McpResource::uri);
        McpResource annotation = method.getAnnotation(McpResource.class);
        String text = String.valueOf(method.invoke(beanOf(method)));
        Map<String, Object> content = new LinkedHashMap<>();
        content.put("uri", uri);
        content.put("mimeType", annotation.mimeType());
        content.put("text", text);
        return Map.of("contents", List.of(content));
    }

    @PostMapping("/prompts/{name}")
    public Map<String, Object> getPrompt(@PathVariable String name, @RequestBody(required = false) Map<String, Object> arguments) throws Exception {
        Method method = findMethod(McpPrompt.class, name, McpPrompt::name);
        Object text = method.invoke(beanOf(method), bindArguments(method, arguments));
        return Map.of(
                "description", method.getAnnotation(McpPrompt.class).description(),
                "messages", List.of(Map.of(
                        "role", "user",
                        "content", Map.of("type", "text", "text", String.valueOf(text)))));
    }

    private <A extends Annotation> Method findMethod(Class<A> annotationType, String value, Function<A, String> nameOf) {
        for (Object bean : applicationContext.getBeansWithAnnotation(org.springframework.stereotype.Component.class).values()) {
            Class<?> targetClass = AopUtils.getTargetClass(bean);
            for (Method method : targetClass.getDeclaredMethods()) {
                A annotation = method.getAnnotation(annotationType);
                if (annotation != null && value.equals(nameOf.apply(annotation))) {
                    return method;
                }
            }
        }
        throw new IllegalArgumentException("未找到能力：" + value);
    }

    private Object beanOf(Method method) {
        return applicationContext.getBean(method.getDeclaringClass());
    }

    private Object[] bindArguments(Method method, Map<String, Object> arguments) {
        Parameter[] parameters = method.getParameters();
        Object[] values = new Object[parameters.length];
        List<Object> positional = arguments == null ? List.of() : new ArrayList<>(arguments.values());
        for (int i = 0; i < parameters.length; i++) {
            Parameter parameter = parameters[i];
            Object raw = arguments == null ? null : arguments.get(parameter.getName());
            if (raw == null && parameters.length == 1 && !positional.isEmpty()) {
                raw = positional.get(0);
            }
            values[i] = convert(raw, parameter.getType());
        }
        return values;
    }

    private Object convert(Object raw, Class<?> type) {
        if (raw == null || type.isInstance(raw)) {
            return raw;
        }
        if (type == String.class) {
            return String.valueOf(raw);
        }
        if (type == int.class || type == Integer.class) {
            return ((Number) raw).intValue();
        }
        if (type == long.class || type == Long.class) {
            return ((Number) raw).longValue();
        }
        if (type == double.class || type == Double.class) {
            return ((Number) raw).doubleValue();
        }
        if (type == boolean.class || type == Boolean.class) {
            return Boolean.valueOf(String.valueOf(raw));
        }
        return raw;
    }
}
