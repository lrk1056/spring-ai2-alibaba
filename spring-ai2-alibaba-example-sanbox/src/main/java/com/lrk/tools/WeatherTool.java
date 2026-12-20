package com.lrk.tools;

import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.function.FunctionToolCallback;
import org.springframework.stereotype.Component;

import java.util.Random;
import java.util.function.Function;

/**
 * 天气工具：返回模拟数据，演示一个查询型工具如何接入 ReactAgent。
 * 真实项目中这里会调用天气 API。
 */
@Slf4j
@Component
public class WeatherTool {

    private final Random random = new Random();

    public ToolCallback getWeatherTool() {
        return FunctionToolCallback.builder("getWeather", (Function<WeatherRequest, String>) request -> {
                    log.info("天气查询：{}", request.city());
                    // 模拟天气数据
                    String[] conditions = {"晴", "多云", "小雨", "阴"};
                    String condition = conditions[random.nextInt(conditions.length)];
                    int temperature = 5 + random.nextInt(30);   // 5~35℃
                    int humidity = 40 + random.nextInt(40);     // 40~80%
                    return String.format("%s: 天气 %s, 温度: %d°C, 湿度: %d%%", request.city(), condition, temperature, humidity);
                })
                .description("获取一个城市的天气信息")
                .inputType(WeatherRequest.class)
                .build();
    }

    public record WeatherRequest(String city) {
    }
}
