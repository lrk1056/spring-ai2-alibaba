package com.lrk.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.lrk.model.SessionVo;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * 会话表 Mapper：演示 MyBatis-Plus 注解方式查询，不写 XML。
 * <p>
 * 继承 {@link BaseMapper} 即可获得单表 CRUD；额外用 {@code @Select} 注解写联表查询。
 */
@Mapper
public interface SessionMapper extends BaseMapper<SessionVo> {

    /**
     * 按归属人查会话列表。
     * <p>
     * 关键点：Session 没有 owner 字段，归属人由元数据键 {@code principalName}
     * 存进 AI_SESSION_INDEX 索引表（attr_name / attr_value），而不是 AI_SESSION 主表的列。
     * 所以这里联表查询索引表，用别名 principalName / createdAt 直接映射到 {@link SessionVo}。
     * <p>
     * 若写成 {@code SELECT ... FROM AI_SESSION WHERE principal_name = #{userId}} 会报
     * "Unknown column 'principal_name'"，这是本工程实测踩到的坑。
     *
     * @param userId 归属人（Spring Security 里 Principal.getName() 的值）
     * @return 该归属人的会话列表（按创建时间倒序）
     */
    @Select("""
            SELECT s.id, idx.attr_value AS principalName, s.created_at AS createdAt
            FROM AI_SESSION s
            JOIN AI_SESSION_INDEX idx ON idx.session_id = s.id
            WHERE idx.attr_name = 'principalName' AND idx.attr_value = #{userId}
            ORDER BY s.created_at DESC
            """)
    List<SessionVo> findByUserId(@Param("userId") String userId);
}
