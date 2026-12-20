package com.lrk.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** 工具描述信息 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ToolInfo {
    private String name;
    private String description;
    private String category;
}
