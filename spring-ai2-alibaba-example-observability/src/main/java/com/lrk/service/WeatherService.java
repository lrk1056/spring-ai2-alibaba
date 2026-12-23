package com.lrk.service;

import org.springframework.stereotype.Service;

/**
 * 本地模拟天气服务：不依赖外部天气 API，保证示例可离线运行。
 * 通过 FunctionToolCallback 暴露给模型，工具调用过程同样会进入 Observation 链路。
 */
@Service
public class WeatherService {

    /**
     * 根据城市返回模拟天气文本。被 FunctionToolCallback 包装后由模型在需要时触发调用。
     *
     * @param request 工具入参，包含城市名 city
     * @return 供模型组织最终回答的天气描述
     */
    public String getWeather(WeatherRequest request) {
        String city = request == null || request.city() == null || request.city().isBlank() ? "杭州" : request.city();
        return city + "今天晴，气温 18~26℃，东南风 2 级，适合出行。";
    }

    /**
     * 工具入参：城市名。字段名会作为 JSON Schema 的属性名提供给模型。
     */
    public record WeatherRequest(String city) {
    }
}
