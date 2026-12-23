package com.lrk.model;

import lombok.Data;

/**
 * 业务知识：表结构之外的口径、别名、枚举值等补充说明，参与召回后拼进 SQL 提示词。
 */
@Data
public class EvidenceRequest {

    /** 知识标题，例如「订单状态取值」 */
    private String title;

    /** 知识类型：metric（指标口径）/ term（业务术语）/ rule（查询规则）/ sql（示例 SQL） */
    private String evidenceType;

    /** 知识正文，建议一句话说清一个事实 */
    private String content;
}
