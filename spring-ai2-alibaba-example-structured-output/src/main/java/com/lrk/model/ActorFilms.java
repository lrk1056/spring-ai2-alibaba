package com.lrk.model;

import com.fasterxml.jackson.annotation.JsonPropertyOrder;
import lombok.Data;

import java.util.List;

/**
 * 演员及其代表作：作为结构化输出的目标 Bean。
 *
 * <p>用 {@link JsonPropertyOrder} 固定字段顺序，让 BeanOutputConverter
 * 生成的 JSON Schema 与反序列化结果字段顺序稳定，便于对照调试。
 */
@Data
@JsonPropertyOrder({"actor", "movies"})
public class ActorFilms {

    /** 演员姓名 */
    private String actor;

    /** 代表作列表 */
    private List<String> movies;
}
