package com.lrk.model;

import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 会话列表视图对象，用于 MyBatis-Plus 查询映射 AI_SESSION 表。
 * <p>
 * 只保留列表需要的三列：id、归属人、创建时间。
 * 注意：真实 AI_SESSION 表并没有 principal_name 列；归属人 principalName 存在于
 * AI_SESSION_INDEX 索引表（attr_name='principalName', attr_value=归属人），
 * 由 SessionMapper 的联表 @Select 查询后以别名 principalName 映射到这里，
 * 因此该字段用 {@code @TableField(exist = false)} 标记为非表中字段，避免污染 BaseMapper 的 CRUD。
 */
@Data
@TableName("AI_SESSION")
public class SessionVo {

    /** 会话 id，对应 AI_SESSION.id（主键） */
    private String id;

    /** 归属人，来自 AI_SESSION_INDEX.attr_value，不是 AI_SESSION 的物理列 */
    @TableField(exist = false)
    private String principalName;

    /** 创建时间，对应 AI_SESSION.created_at */
    private LocalDateTime createdAt;
}
