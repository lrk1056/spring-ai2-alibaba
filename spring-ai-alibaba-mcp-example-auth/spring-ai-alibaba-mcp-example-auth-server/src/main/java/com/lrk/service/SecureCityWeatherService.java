package com.lrk.service;

import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;
import lombok.extern.slf4j.Slf4j;

import java.util.Locale;
import java.util.Map;

@Slf4j
@Component
public class SecureCityWeatherService {

    // 演示数据：key 为拼音（便于按拼音匹配），value 中保存中文城市名与天气
    private static final Map<String, SecureWeather> WEATHER = Map.of(
            "beijing", new SecureWeather("北京", "晴", 27, "OAuth2 或 API Key 调用成功"),
            "shanghai", new SecureWeather("上海", "多云", 29, "OAuth2 或 API Key 调用成功"),
            "hangzhou", new SecureWeather("杭州", "小雨", 25, "OAuth2 或 API Key 调用成功"),
            "shenzhen", new SecureWeather("深圳", "雷阵雨", 31, "OAuth2 或 API Key 调用成功"));

    @Tool(description = "查询指定城市的安全天气信息（需要鉴权）")
    public SecureWeather getSecureWeather(@ToolParam(description = "城市名称，支持中文或拼音，例如 北京、上海、杭州、深圳") String city) {
        log.info("安全天气工具被调用，入参城市：{}", city);
        SecureWeather weather = lookup(city);
        log.info("安全天气工具调用完成，城市：{}，返回结果：{}", city, weather);
        return weather;
    }

    private SecureWeather lookup(String city) {
        // 兼容中文城市名和拼音两种入参：中文转小写后与拼音 key 比对，或直接与中文城市名忽略大小写比对
        String normalized = city == null ? "" : city.trim().toLowerCase(Locale.ROOT);
        return WEATHER.entrySet().stream()
                .filter(entry -> entry.getKey().equals(normalized) || entry.getValue().city().equalsIgnoreCase(city))
                .map(Map.Entry::getValue)
                .findFirst()
                .orElseThrow(() -> {
                    log.warn("安全天气工具查询失败，未找到城市：{}", city);
                    return new IllegalArgumentException("未知城市：" + city);
                });
    }

    public record SecureWeather(String city, String condition, int temperature, String message) {
    }
}
