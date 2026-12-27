package com.lrk.agent.flight.config;

import lombok.extern.slf4j.Slf4j;
import com.alibaba.cloud.ai.graph.agent.ReactAgent;
import com.alibaba.cloud.ai.graph.checkpoint.savers.MemorySaver;
import com.lrk.agent.flight.service.BookingTools;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.method.MethodToolCallbackProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 课程29：航班客服 Agent 配置。
 * <p>
 * 把 BookingTools（查询 / 改期 / 取消）注册为工具，由 Agent 自主调用。
 */
@Configuration
@Slf4j
public class FlightAgentConfig {

    @Bean
    public ReactAgent flightAgent(ChatModel chatModel, BookingTools bookingTools) {
        ToolCallback[] tools = MethodToolCallbackProvider.builder()
                .toolObjects(bookingTools)
                .build()
                .getToolCallbacks();
        log.info("[Flight] 初始化航班客服 Agent，注册工具数量：{}", tools.length);
        return ReactAgent.builder()
                .name("flightAgent")
                .description("航空公司航班预订客服助手，支持查询预订、修改日期、取消预订")
                .instruction("""
                        你是一个友好的中文航空公司客服助手，负责处理航班预订相关请求。
                        可用工具：get_booking_details（查询预订）、change_booking_date（修改日期）、cancel_booking（取消预订）。
                        工作要求：
                        1. 涉及具体预订信息时，必须调用工具查询或操作，不要编造预订编号、航班号或日期。
                        2. 用户没有提供预订编号时，先询问预订编号（示例：0000001）。
                        3. 改期需要用户明确提供新日期（yyyy-MM-dd）；取消预订前向用户确认一次。
                        4. 操作完成后，用中文简洁说明结果。
                        """)
                .model(chatModel)
                .tools(tools)
                .saver(new MemorySaver())   // 保存 checkpoint 到内存，方便调试
                .enableLogging(true)
                .build();
    }
}
