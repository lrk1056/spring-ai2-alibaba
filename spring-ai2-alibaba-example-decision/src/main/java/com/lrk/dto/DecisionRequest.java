package com.lrk.dto;

/**
 * 工单分诊请求。
 *
 * @param ticketId 工单编号，可为空
 * @param content  工单正文
 */
public record DecisionRequest(String ticketId, String content) {
}
