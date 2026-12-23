package com.lrk.service;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import com.alibaba.fastjson2.JSON;
import com.lrk.model.Nl2SqlResult;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.document.Document;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * NL2SQL 核心步骤：召回上下文、生成 SQL、校验执行、总结结果。
 *
 * <p>方法保持独立，既可以被 /nl2sql/simple 顺序调用，也可以被 StateGraph 的节点分别调用。</p>
 */
@Slf4j
@Service
public class Nl2SqlService {

    // 召回的表结构条数
    private static final int SCHEMA_TOP_K = 4;

    // 召回的业务知识条数
    private static final int EVIDENCE_TOP_K = 3;

    /** 单次查询最多返回行数，避免把大结果整表拉回内存 */
    private static final int MAX_ROWS = 200;

    /** 交给模型总结的最多行数，控制提示词长度 */
    private static final int SUMMARY_ROWS = 30;

    /** 匹配任意位置（包括换行后）的 LIMIT 子句，避免只判断 " limit " 导致重复拼接 LIMIT */
    private static final Pattern LIMIT_PATTERN = Pattern.compile("(?i)\\blimit\\s+\\d+");

    /** MySQL 风格时间运算：CURRENT_DATE - INTERVAL '30 days' */
    private static final Pattern INTERVAL_PATTERN = Pattern.compile(
            "(CURRENT_DATE|CURRENT_TIMESTAMP|NOW\\s*\\(\\s*\\))\\s*([+-])\\s*INTERVAL\\s*'?(\\d+)\\s*(DAY|MONTH|YEAR|HOUR|MINUTE)S?'?",
            Pattern.CASE_INSENSITIVE);

    /** MySQL 风格时间函数：DATE_SUB(CURRENT_DATE, INTERVAL 30 DAY) / DATE_ADD(...) */
    private static final Pattern DATE_FUNC_PATTERN = Pattern.compile(
            "DATE_(ADD|SUB)\\s*\\(\\s*(CURRENT_DATE|CURRENT_TIMESTAMP|NOW\\s*\\(\\s*\\))\\s*,\\s*INTERVAL\\s*'?(\\d+)\\s*(DAY|MONTH|YEAR|HOUR|MINUTE)S?'?\\s*\\)",
            Pattern.CASE_INSENSITIVE);

    @Resource
    private ChatClient nl2SqlChatClient;

    @Resource
    private SchemaVectorService schemaVectorService;

    @Resource
    private JdbcTemplate jdbcTemplate;

    @Value("classpath:/prompts/nl2sql-sql.st")
    private org.springframework.core.io.Resource sqlPrompt;

    @Value("classpath:/prompts/nl2sql-answer.st")
    private org.springframework.core.io.Resource answerPrompt;

    /** 简单链路：召回 -> 生成 -> 执行 -> 总结，一个方法串起来，便于对照图编排版本 */
    public Nl2SqlResult nl2sql(String question) {
        log.info("nl2sql: {}", question);

        long start = System.currentTimeMillis();
        String recallSchema = recallSchema(question);
        String recallEvidence = recallEvidence(question);
        log.info("recallSchema: {}", recallSchema);
        log.info("recallEvidence: {}", recallEvidence);

        var sql = generateSql(question, recallSchema, recallEvidence);
        log.info("LLM generateSql: {}", sql);
        List<Map<String, Object>> rows = execute(sql);
        log.info("SQL execute rows: {}", JSON.toJSONString(rows));
        String answer = summarize(question, sql, rows);

        Nl2SqlResult result = Nl2SqlResult.builder()
                .question(question)
                .sql(sql)
                .columns(columnsOf(rows))
                .rows(rows)
                .rowCount(rows.size())
                .answer(answer)
                .build();
        result.setElapsedMs(System.currentTimeMillis() - start);
        return result;
    }

    /** 召回与问题相关的表结构，拼成提示词中的 schema 段 */
    public String recallSchema(String question) {
        List<Document> documents = schemaVectorService.recallDocuments(question, SchemaVectorService.TYPE_SCHEMA, SCHEMA_TOP_K);
        if (CollUtil.isEmpty(documents)) {
            return "（向量库中没有表结构，请先调用 POST /nl2sql/vector/init 完成初始化）";
        }
        return documents.stream().map(Document::getText).collect(Collectors.joining("\n\n"));
    }

    /** 召回业务知识；没有录入时给一句明确说明，避免模型自由发挥口径 */
    public String recallEvidence(String question) {
        List<Document> documents = schemaVectorService.recallDocuments(question, SchemaVectorService.TYPE_EVIDENCE, EVIDENCE_TOP_K);
        return CollUtil.isEmpty(documents) ? "（暂无业务知识）" : documents.stream().map(Document::getText).collect(Collectors.joining("\n"));
    }

    /** 调用模型生成 SQL，并做一次清洗 */
    public String generateSql(String question, String schema, String evidence) {
        String content = nl2SqlChatClient.prompt()
                .user(user -> user.text(sqlPrompt)
                        .param("today", LocalDate.now().toString())
                        .param("schema", schema)
                        .param("evidence", evidence)
                        .param("question", StrUtil.nullToEmpty(question)))
                .call()
                .content();
        return normalizeDateFunctions(cleanSql(content));
    }

    /**
     * 校验并执行 SQL。只允许 SELECT / WITH 开头，命中写操作关键字直接拒绝。
     */
    public List<Map<String, Object>> execute(String sql) {
        String safeSql = normalizeDateFunctions(cleanSql(sql));
        String lower = safeSql.toLowerCase(Locale.ROOT);
        boolean selectOnly = lower.startsWith("select") || lower.startsWith("with");
        boolean containsWrite = StrUtil.containsAny(lower, " insert ", " update ", " delete ", " drop ", " alter ", " truncate ", " create ", " grant ", " merge ", " call ");
        if (!selectOnly || containsWrite) {
            throw new IllegalArgumentException("只允许执行 SELECT 查询，当前 SQL：" + safeSql);
        }

        // 没有 LIMIT 时补一个，避免示例库之外的表把结果整表读进内存
        String limitedSql = LIMIT_PATTERN.matcher(safeSql).find() ? safeSql : safeSql + " limit " + MAX_ROWS;
        return jdbcTemplate.queryForList(limitedSql);
    }

    /** 把结果行交给模型解读，失败时退化为行数说明，不影响查询结果返回 */
    public String summarize(String question, String sql, List<Map<String, Object>> rows) {
        if (CollUtil.isEmpty(rows)) {
            return "未查询到符合条件的数据。";
        }
        List<Map<String, Object>> sample = rows.size() > SUMMARY_ROWS ? rows.subList(0, SUMMARY_ROWS) : rows;
        try {
            return nl2SqlChatClient.prompt()
                    .user(user -> user.text(answerPrompt)
                            .param("question", StrUtil.nullToEmpty(question))
                            .param("sql", sql)
                            .param("rowCount", String.valueOf(rows.size()))
                            .param("rows", JSON.toJSONString(sample)))
                    .call()
                    .content();
        }
        catch (Exception e) {
            log.warn("结果总结失败，返回行数说明：{}", e.getMessage());
            return StrUtil.format("查询返回 {} 行数据，模型总结失败，请直接查看 rows 字段。", rows.size());
        }
    }

    /**
     * 把常见的 MySQL 时间写法归一化成 H2 支持的 DATEADD 写法。
     * 例如 CURRENT_DATE - INTERVAL '30 days' -> DATEADD('DAY', -30, CURRENT_DATE)。
     */
    public String normalizeDateFunctions(String sql) {
        Matcher matcher = INTERVAL_PATTERN.matcher(sql);
        StringBuffer buffer = new StringBuffer();
        while (matcher.find()) {
            String unit = normalizeDateUnit(matcher.group(4));
            String sign = "-".equals(matcher.group(2)) ? "-" : "";
            String replacement = "DATEADD('" + unit + "', " + sign + matcher.group(3) + ", " + normalizeDateBase(matcher.group(1)) + ")";
            matcher.appendReplacement(buffer, Matcher.quoteReplacement(replacement));
        }
        matcher.appendTail(buffer);

        Matcher funcMatcher = DATE_FUNC_PATTERN.matcher(buffer.toString());
        StringBuffer funcBuffer = new StringBuffer();
        while (funcMatcher.find()) {
            String unit = normalizeDateUnit(funcMatcher.group(4));
            String sign = "SUB".equalsIgnoreCase(funcMatcher.group(1)) ? "-" : "";
            String replacement = "DATEADD('" + unit + "', " + sign + funcMatcher.group(3) + ", " + normalizeDateBase(funcMatcher.group(2)) + ")";
            funcMatcher.appendReplacement(funcBuffer, Matcher.quoteReplacement(replacement));
        }
        funcMatcher.appendTail(funcBuffer);
        return funcBuffer.toString();
    }

    private static String normalizeDateUnit(String unit) {
        String upper = unit.toUpperCase(Locale.ROOT);
        return upper.endsWith("S") ? upper.substring(0, upper.length() - 1) : upper;
    }

    private static String normalizeDateBase(String base) {
        String upper = base.toUpperCase(Locale.ROOT).replaceAll("\\s+", "");
        return "NOW()".equals(upper) ? "CURRENT_TIMESTAMP" : upper;
    }

    /** 去掉 markdown 代码块、结尾分号与多余空白，得到可直接执行的 SQL */
    public String cleanSql(String raw) {
        String sql = StrUtil.nullToEmpty(raw);
        if (sql.contains("```")) {
            sql = StrUtil.subBetween(sql, "```", "```");
        }
        sql = StrUtil.trim(sql);
        sql = StrUtil.removePrefixIgnoreCase(sql, "sql").trim();
        sql = StrUtil.removeSuffix(sql.trim(), ";").trim();
        return sql;
    }

    private List<String> columnsOf(List<Map<String, Object>> rows) {
        return rows.isEmpty() ? List.of() : List.copyOf(rows.get(0).keySet());
    }
}
