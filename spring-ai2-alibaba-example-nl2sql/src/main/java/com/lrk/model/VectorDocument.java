package com.lrk.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * 向量库中的一条文档：用于页面展示当前已入库的表结构与业务知识。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class VectorDocument {

    /** 文档 id，例如 schema:orders */
    private String id;

    /** 文档类型：schema / evidence */
    private String vectorType;

    /** 展示名称：表名或知识标题 */
    private String title;

    /** 文档正文 */
    private String text;

    /** 业务知识类型，仅 evidence 文档有值 */
    private String evidenceType;

    /** 入库时间 */
    private LocalDateTime createdAt;
}
