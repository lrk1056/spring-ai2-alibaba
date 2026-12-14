package com.lrk.tools;

import cn.hutool.core.date.DateUtil;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.stereotype.Component;

/**
 * 日期时间工具：无入参工具示例，底层使用 Hutool 的 DateUtil 取当前时间。
 */
@Slf4j
@Component
public class DateTimeTools {

    /** 无参数工具：模型不需要填参数，直接调用即可 */
    @Tool(description = "获取当前日期时间，格式 yyyy-MM-dd HH:mm:ss，用于回答“现在几点”“今天日期”类问题")
    public String currentDate() {
        log.info("日期时间工具被调用");
        return DateUtil.now();
    }
}
