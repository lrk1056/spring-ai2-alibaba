package com.lrk.tools;

import com.alibaba.fastjson2.JSON;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.lrk.mapper.OrderMapper;
import com.lrk.model.Order;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

/**
 * 真实查库工具：演示"模型填参数 -> Java 工具执行 SQL -> 结果回给模型总结"的完整链路。
 */
@Slf4j
@Component
public class OrderTools {

    @Resource
    private OrderMapper orderMapper;

    /**
     * 订单查询工具。用 LambdaQueryWrapper 避免手写字符串列名，编译期就能发现字段错误。
     */
    @Tool(description = "根据订单号查询订单详情，返回订单 JSON 字符串；查不到返回“订单不存在”")
    public String getOrderByNo(@ToolParam(description = "订单号，例如：SO001") String orderNo) {
        log.info("订单工具被调用，orderNo={}", orderNo);

        LambdaQueryWrapper<Order> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(Order::getOrderNo, orderNo);
        Order order = orderMapper.selectOne(wrapper);

        if (order == null) {
            return "订单不存在";
        }
        // fastjson2 直接序列化实体；LocalDateTime、BigDecimal 都能正常输出
        return JSON.toJSONString(order);
    }
}
