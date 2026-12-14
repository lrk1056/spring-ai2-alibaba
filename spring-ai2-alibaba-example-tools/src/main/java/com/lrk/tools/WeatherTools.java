package com.lrk.tools;

import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

/**
 * 天气查询工具：返回模拟数据，用来演示最基础的 @Tool 声明方式。
 */
@Slf4j
@Component
public class WeatherTools {

    /**
     * @Tool 的 description 会写进工具 JSON Schema，模型靠它判断"什么时候该调用这个工具"。
     * @ToolParam 的 description 会写进参数 Schema，模型靠它决定参数怎么填。
     */
    @Tool(description = "查询指定城市的当前天气，返回天气状况和温度（模拟数据）")
    public String getWeather(@ToolParam(description = "城市名称，例如：北京") String city) {
        log.info("天气工具被调用，city={}", city);
        return city + " 晴 25℃";
    }
}
