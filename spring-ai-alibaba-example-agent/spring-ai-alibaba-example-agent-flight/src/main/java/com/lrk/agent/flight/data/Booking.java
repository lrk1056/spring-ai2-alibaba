package com.lrk.agent.flight.data;

/**
 * 航班预订记录（演示数据，保存在内存中）。
 *
 * @param bookingNumber 预订编号
 * @param customerName  乘客姓名
 * @param flightNumber  航班号
 * @param origin        出发城市
 * @param destination   到达城市
 * @param date          出行日期（yyyy-MM-dd）
 * @param status        预订状态：已确认 / 已取消
 */
public record Booking(String bookingNumber,
                      String customerName,
                      String flightNumber,
                      String origin,
                      String destination,
                      String date,
                      String status) {

    public Booking withDate(String newDate) {
        return new Booking(bookingNumber, customerName, flightNumber, origin, destination, newDate, status);
    }

    public Booking withStatus(String newStatus) {
        return new Booking(bookingNumber, customerName, flightNumber, origin, destination, date, newStatus);
    }
}
