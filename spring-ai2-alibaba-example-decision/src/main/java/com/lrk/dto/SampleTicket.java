package com.lrk.dto;

/**
 * 前端“填入示例”使用的工单。
 *
 * @param ticketId 示例工单编号
 * @param content  示例正文
 */
public record SampleTicket(String ticketId, String content) {
}
