package com.lrk.model;

import lombok.Data;

/**
 * 向量检索请求：按问题语义检索表结构或业务知识。
 */
@Data
public class VectorSearchRequest {

    /** 检索语句，通常直接使用用户问题 */
    private String query = "";

    /** 返回条数 */
    private int topK = 5;

    /** 文档类型：schema / evidence；留空表示不限制 */
    private String vectorType;
}
