package com.lrk.dto;

import lombok.Data;

/**
 * 语音合成请求参数。
 */
@Data
public class TtsRequest {

    /** 要朗读的文本 */
    private String text;

    /** 音色，例如 Cherry / Ethan，可选 */
    private String voice;

    /** 语速，0.5 ~ 2.0，默认 1.0 */
    private Float rate;
}
