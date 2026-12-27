package com.lrk.agent.voice.tools;

import lombok.extern.slf4j.Slf4j;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

/**
 * 语音助手工具：查询航班预订。
 */
@Component
@Slf4j
public class BookingTool {

    /** 预订数据（演示用内存数据）：预订编号 -> 描述 */
    public static final Map<String, String> BOOKINGS = new ConcurrentHashMap<>(Map.of(
            "0001", "张三，航班 CA1234，北京→上海，日期 2026-01-15",
            "0002", "李四，航班 MU5678，上海→广州，日期 2026-02-20"
    ));

    @Tool(name = "query_booking", description = "根据预订编号查询航班预订详情，例如：0001")
    public String queryBooking(@ToolParam(description = "预订编号，4 位数字字符串") String bookingNumber) {
        log.info("[Voice] 工具 query_booking 被调用，bookingNumber={}", bookingNumber);
        String booking = bookingNumber == null ? null : BOOKINGS.get(bookingNumber.trim());
        return booking == null ? "没有找到预订编号为 " + bookingNumber + " 的预订" : booking;
    }
}
