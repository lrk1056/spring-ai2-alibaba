package com.lrk.service;

import cn.hutool.core.util.StrUtil;
import com.lrk.security.UserInfoHolder;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;

@Slf4j
@Component
public class TimeService {

    @Tool(description = "获取指定城市的当前时间")
    public String getCityTimeMethod(@ToolParam(description = "时区 ID，例如 Asia/Shanghai") String timeZoneId) {
        // 根据传入的时区 ID 计算该时区的当前时间
        ZonedDateTime zonedDateTime = ZonedDateTime.now(ZoneId.of(timeZoneId));
        String time = zonedDateTime.format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss z"));
        // 演示从业务上下文（UserInfoHolder）读取当前登录用户，未获取到时返回“匿名用户”
        String userInfo = StrUtil.blankToDefault(UserInfoHolder.getUserInfo(), "匿名用户");
        String result = "当前用户：" + userInfo + "，时区：" + timeZoneId + "，当前时间：" + time;
        log.info("时间工具调用完成，入参时区：{}，当前用户：{}，返回结果：{}", timeZoneId, userInfo, result);
        return result;
    }

}
