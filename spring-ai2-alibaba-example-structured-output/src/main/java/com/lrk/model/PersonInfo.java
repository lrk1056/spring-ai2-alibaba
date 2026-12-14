package com.lrk.model;

import com.fasterxml.jackson.annotation.JsonPropertyOrder;
import lombok.Data;

/**
 * 人物基本信息：用于演示「同一套 converter 机制可套用到任意 DTO」。
 * 可配合 BeanOutputConverter&lt;List&lt;PersonInfo&gt;&gt; 做列表结构化输出。
 */
@Data
@JsonPropertyOrder({"name", "age", "city"})
public class PersonInfo {

    /** 姓名 */
    private String name;

    /** 年龄 */
    private Integer age;

    /** 所在城市 */
    private String city;
}
