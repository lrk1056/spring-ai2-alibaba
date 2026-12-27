package com.lrk.agent.flight.service;

import lombok.extern.slf4j.Slf4j;
import com.lrk.agent.flight.data.Booking;
import java.util.Optional;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

/**
 * 机票预订工具集：供航班客服 Agent 调用，完成查询、改期、取消。
 */
@Component
@Slf4j
public class BookingTools {

    private final FlightBookingService bookingService;

    public BookingTools(FlightBookingService bookingService) {
        this.bookingService = bookingService;
    }

    @Tool(name = "get_booking_details", description = "根据预订编号查询航班预订详情，例如：0000001")
    public String getBookingDetails(@ToolParam(description = "预订编号，7 位数字字符串") String bookingNumber) {
        log.info("[Flight] 工具 get_booking_details 被调用，bookingNumber={}", bookingNumber);
        Optional<Booking> booking = bookingService.findBooking(bookingNumber);
        return booking.map(this::format).orElse("未找到预订编号为 " + bookingNumber + " 的预订");
    }

    @Tool(name = "change_booking_date", description = "修改指定预订的出行日期（yyyy-MM-dd），只有已确认的预订可以修改")
    public String changeBookingDate(@ToolParam(description = "预订编号") String bookingNumber,
                                    @ToolParam(description = "新的出行日期，格式 yyyy-MM-dd") String newDate) {
        log.info("[Flight] 工具 change_booking_date 被调用，bookingNumber={}，newDate={}", bookingNumber, newDate);
        Optional<Booking> updated = bookingService.changeDate(bookingNumber, newDate);
        return updated.map(b -> "日期修改成功：" + format(b)).orElse("改期失败：预订不存在、已取消或日期格式不正确");
    }

    @Tool(name = "cancel_booking", description = "取消指定预订，取消后不可恢复")
    public String cancelBooking(@ToolParam(description = "预订编号") String bookingNumber) {
        log.info("[Flight] 工具 cancel_booking 被调用，bookingNumber={}", bookingNumber);
        Optional<Booking> updated = bookingService.cancel(bookingNumber);
        return updated.map(b -> "预订已取消：" + format(b)).orElse("取消失败：预订不存在或已经取消");
    }

    private String format(Booking b) {
        return String.format("预订编号=%s，乘客=%s，航班=%s，%s → %s，日期=%s，状态=%s", b.bookingNumber(), b.customerName(), b.flightNumber(), b.origin(), b.destination(), b.date(), b.status());
    }
}
