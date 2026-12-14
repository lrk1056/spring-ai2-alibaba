package com.lrk.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.lrk.model.Order;
import org.apache.ibatis.annotations.Mapper;

/**
 * 订单 Mapper：继承 BaseMapper 后直接获得 selectOne、insert 等通用 CRUD 方法。
 */
@Mapper
public interface OrderMapper extends BaseMapper<Order> {
}
