package com.lrk.model;

import lombok.AllArgsConstructor;
import lombok.Data;

import java.util.List;
import java.util.Map;

/** 响应体：模型生成的 SQL 与执行结果 */
@Data
@AllArgsConstructor
public class SqlAnswer {
    /** 模型生成的 SQL */
    private String sqlQuery;
    /** SQL 执行结果，每行一个 Map（列名 -> 值） */
    private List<Map<String, Object>> results;
}
