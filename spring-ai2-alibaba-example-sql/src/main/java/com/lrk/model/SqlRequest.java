package com.lrk.model;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/** 请求体：用户的自然语言问题 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class SqlRequest {
    private String question;
}
