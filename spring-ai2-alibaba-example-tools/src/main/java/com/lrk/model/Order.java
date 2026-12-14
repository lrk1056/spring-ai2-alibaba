package com.lrk.model;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 订单实体：与 t_order 表一一对应。
 * 显式写 @TableField 是为了不依赖全局下划线转驼峰配置，便于教学时看清映射关系。
 */
@Data
@TableName("t_order")
public class Order {

    /** 自增主键 */
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    /** 订单号 */
    @TableField("order_no")
    private String orderNo;

    /** 客户名称 */
    @TableField("customer_name")
    private String customerName;

    /** 订单金额 */
    @TableField("amount")
    private BigDecimal amount;

    /** 创建时间 */
    @TableField("create_time")
    private LocalDateTime createTime;
}
