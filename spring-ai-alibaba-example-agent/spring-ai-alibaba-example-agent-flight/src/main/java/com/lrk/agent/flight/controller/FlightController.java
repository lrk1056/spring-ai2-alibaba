package com.lrk.agent.flight.controller;

import lombok.extern.slf4j.Slf4j;
import com.alibaba.cloud.ai.graph.NodeOutput;
import com.alibaba.cloud.ai.graph.RunnableConfig;
import com.alibaba.cloud.ai.graph.agent.ReactAgent;
import com.lrk.agent.flight.support.ChatRequest;
import com.lrk.agent.flight.support.ChatResponse;
import com.lrk.agent.flight.support.AgentSupport;
import com.lrk.agent.flight.data.Booking;
import com.lrk.agent.flight.service.FlightBookingService;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 课程29：航班预订客服接口 + 预订数据查询接口（供前端展示与联动刷新）。
 */
@RestController
@RequestMapping("/flight")
@Slf4j
public class FlightController {

    private final ReactAgent flightAgent;
    private final FlightBookingService bookingService;

    public FlightController(ReactAgent flightAgent, FlightBookingService bookingService) {
        this.flightAgent = flightAgent;
        this.bookingService = bookingService;
    }

    /**
     * 对话接口：返回 Agent 最终回答。
     */
    @PostMapping("/chat")
    public ChatResponse chat(@RequestBody ChatRequest request) {
        String message = request.message();
        if (message == null || message.isBlank()) {
            return new ChatResponse("消息不能为空", null, false);
        }
        String threadId = request.threadId() == null || request.threadId().isBlank() ? UUID.randomUUID().toString() : request.threadId();
        log.info("[Flight] 收到客服对话请求，threadId={}，消息：{}", threadId, message);
        try {
            // 设置线程 ID
            RunnableConfig config = RunnableConfig.builder().threadId(threadId).build();
            // 同步调用
            NodeOutput output = flightAgent.invokeAndGetOutput(message, config).orElse(null);
            // 提取文本
            String answer = AgentSupport.extractText(output);
            if (AgentSupport.isApiKeyError(answer)) {
                return new ChatResponse(AgentSupport.API_KEY_HINT, threadId, false);
            }
            log.info("[Flight] 客服回答完成，threadId={}，长度：{}", threadId, answer.length());
            return new ChatResponse(answer, threadId, true);
        } catch (Exception e) {
            log.error("[Flight] 客服对话失败：{}", e.getMessage(), e);
            return new ChatResponse("处理失败：" + AgentSupport.friendlyMessage(e), threadId, false);
        }
    }

    /**
     * 查询全部预订（前端右侧列表展示）。
     */
    @GetMapping("/bookings")
    public List<Booking> listBookings() {
        return bookingService.listBookings();
    }

    /**
     * 按预订编号查询详情。
     */
    @GetMapping("/bookings/{bookingNumber}")
    public Optional<Booking> getBooking(@PathVariable String bookingNumber) {
        return bookingService.findBooking(bookingNumber);
    }

    /**
     * 重置演示数据。
     */
    @PostMapping("/reset")
    public String reset() {
        bookingService.reset();
        return "已重置航班预订演示数据";
    }

}
