package com.lrk.dto;

import lombok.Data;

/**
 * 语音识别请求参数。
 */
@Data
public class TranscriptionRequest {

    /** 可公网访问的音频文件地址（wav / mp3 等） */
    private String audioUrl;

    /** 音频格式，如 wav / mp3，可选 */
    private String format;

}
