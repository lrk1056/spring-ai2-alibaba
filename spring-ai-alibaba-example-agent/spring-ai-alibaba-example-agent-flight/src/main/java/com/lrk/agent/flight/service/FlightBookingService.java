package com.lrk.agent.flight.service;

import lombok.extern.slf4j.Slf4j;
import com.lrk.agent.flight.data.Booking;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Service;

/**
 * 航班预订内存服务：启动时预置 3 条演示预订，供工具与前端查询/修改/取消。
 */
@Service
@Slf4j
public class FlightBookingService {

    private final Map<String, Booking> bookings = new ConcurrentHashMap<>();

    public FlightBookingService() {
        reset();
    }

    /**
     * 重置为演示数据（测试或演示演示后恢复初始状态）。
     */
    public synchronized void reset() {
        bookings.clear();
        bookings.put("0000001", new Booking("0000001", "张三", "CA1234", "北京", "上海", "2026-01-15", "已确认"));
        bookings.put("0000002", new Booking("0000002", "李四", "MU5678", "上海", "广州", "2026-02-20", "已确认"));
        bookings.put("0000003", new Booking("0000003", "王五", "CZ9012", "广州", "成都", "2026-03-08", "已确认"));
        log.info("[Flight] 已初始化 {} 条航班预订演示数据", bookings.size());
    }

    public List<Booking> listBookings() {
        List<Booking> list = new ArrayList<>(bookings.values());
        list.sort(Comparator.comparing(Booking::bookingNumber));
        return list;
    }

    public Optional<Booking> findBooking(String bookingNumber) {
        if (bookingNumber == null) {
            return Optional.empty();
        }
        return Optional.ofNullable(bookings.get(bookingNumber.trim()));
    }

    /**
     * 修改预订日期，仅「已确认」状态可修改。
     */
    public Optional<Booking> changeDate(String bookingNumber, String newDate) {
        return findBooking(bookingNumber)
                .filter(b -> "已确认".equals(b.status()) && newDate != null && !newDate.isBlank())
                .map(b -> {
                    Booking updated = b.withDate(newDate.trim());
                    bookings.put(b.bookingNumber(), updated);
                    log.info("[Flight] 预订 {} 日期由 {} 修改为 {}", bookingNumber, b.date(), newDate);
                    return updated;
                });
    }

    /**
     * 取消预订。
     */
    public Optional<Booking> cancel(String bookingNumber) {
        return findBooking(bookingNumber)
                .filter(b -> "已确认".equals(b.status()))
                .map(b -> {
                    Booking updated = b.withStatus("已取消");
                    bookings.put(b.bookingNumber(), updated);
                    log.info("[Flight] 预订 {} 已取消", bookingNumber);
                    return updated;
                });
    }
}
