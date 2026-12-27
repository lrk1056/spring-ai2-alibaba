package com.lrk.agent.voice.tools;

import lombok.extern.slf4j.Slf4j;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

/**
 * 语音助手工具：修改航班日期。
 */
@Component
@Slf4j
public class FlightChangeTool {

    /** 预订编号 -> 当前日期 */
    private final Map<String, String> bookingDates = new ConcurrentHashMap<>(Map.of(
            "0001", "2026-01-15",
            "0002", "2026-02-20"
    ));

    @Tool(name = "change_flight_date", description = "修改指定预订的航班出行日期（yyyy-MM-dd），例如预订编号 0001")
    public String changeFlightDate(@ToolParam(description = "预订编号") String bookingNumber,
                                   @ToolParam(description = "新的出行日期，格式 yyyy-MM-dd") String newDate) {
        log.info("[Voice] 工具 change_flight_date 被调用，bookingNumber={}，newDate={}", bookingNumber, newDate);
        if (bookingNumber == null || !bookingDates.containsKey(bookingNumber.trim())) {
            return "改期失败：预订 " + bookingNumber + " 不存在";
        }
        if (newDate == null || !newDate.matches("\\d{4}-\\d{2}-\\d{2}")) {
            return "改期失败：日期格式需要为 yyyy-MM-dd";
        }
        String oldDate = bookingDates.put(bookingNumber.trim(), newDate.trim());
        log.info("[Voice] 预订 {} 日期由 {} 改为 {}", bookingNumber, oldDate, newDate);
        return "改期成功：预订 " + bookingNumber + " 的日期由 " + oldDate + " 改为 " + newDate;
    }
}
