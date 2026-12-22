package com.lrk.controller;

import cn.hutool.core.util.StrUtil;
import com.lrk.exception.SqlGenerationException;
import com.lrk.model.SqlAnswer;
import com.lrk.model.SqlRequest;
import jakarta.annotation.Resource;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

/**
 * 课程19：接收自然语言问题，由模型生成 SQL，校验后在本服务的 H2 内存库上执行。
 * 流程：读 DDL -> 模板渲染提示词 -> 模型输出裸 SQL -> 只放行 SELECT -> JdbcTemplate 执行并返回结果。
 */
@RestController
public class SqlController {

    /** classpath 下的建表 DDL（schema.sql），作为提示词中的 {ddl}，让模型知道有哪些表和字段 */
    @Value("classpath:/schema.sql")
    private org.springframework.core.io.Resource ddlResource;

    /** classpath 下的提示词模板（sql-prompt-template.st），含 {question} 与 {ddl} 两个占位符 */
    @Value("classpath:/sql-prompt-template.st")
    private org.springframework.core.io.Resource sqlPromptTemplateResource;

    @Resource
    private ChatClient chatClient;

    @Resource
    private JdbcTemplate jdbcTemplate;

    /** 自然语言查数据库：入参 {"question": "..."}，返回生成的 SQL 与查询结果 */
    @PostMapping("/sql")
    public SqlAnswer sql(@RequestBody SqlRequest sqlRequest) throws Exception {
        // 1. 读取建表 DDL，作为上下文注入提示词
        String schema = ddlResource.getContentAsString(StandardCharsets.UTF_8);

        // 2. 用模板文件渲染提示词，调用模型生成裸 SQL（模板要求只返回 SQL 本身，不带 markdown）
        String query = chatClient.prompt()
                .user(userSpec -> userSpec
                        .text(sqlPromptTemplateResource)
                        .param("question", sqlRequest.getQuestion())
                        .param("ddl", schema))
                .call()
                .content();

        // 3. 安全校验：只有 SELECT 才允许在数据库上执行；写操作或"不支持"的答复直接抛 417
        if (StrUtil.isNotBlank(query) && StrUtil.startWithIgnoreCase(query.trim(), "select")) {
            List<Map<String, Object>> results = jdbcTemplate.queryForList(query.trim());
            return new SqlAnswer(query.trim(), results);
        }

        throw new SqlGenerationException(query);
    }
}
