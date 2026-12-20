package com.lrk.dto;

import lombok.Data;

/**
 * 文生图请求参数。
 */
@Data
public class ImageRequest {

    /** 画面描述，例如“一只戴墨镜的橘猫在沙滩上冲浪” */
    private String prompt;

    /** 画面宽度（像素），可选 */
    private Integer width;

    /** 画面高度（像素），可选 */
    private Integer height;

}
