package com.lrk.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;
import java.util.Map;

/**
 * NL2SQL 结果：生成的 SQL、执行结果与自然语言结论。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Nl2SqlResult {

    /** 原始问题 */
    private String question;

    /** 模型生成并实际执行的 SQL */
    private String sql;

    /** 结果列名，按查询返回顺序 */
    private List<String> columns;

    /** 查询结果，单行以列名 -> 值表示 */
    private List<Map<String, Object>> rows;

    /** 结果行数 */
    private int rowCount;

    /** 模型对查询结果的解读，失败时给出行数说明 */
    private String answer;

    /** 整条链路耗时（毫秒） */
    private long elapsedMs;
}
