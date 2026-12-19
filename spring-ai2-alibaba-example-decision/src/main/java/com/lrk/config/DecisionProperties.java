package com.lrk.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/**
 * 百炼决策模型配置。
 *
 * <p>百炼的 decision-model 走 System One 协议，地址固定为
 * {@code https://{WorkspaceId}.cn-beijing.maas.aliyuncs.com/compatible-mode}。</p>
 */
@Data
@ConfigurationProperties(prefix = "spring.ai.alibaba.decision")
public class DecisionProperties {

    /** 百炼 API Key；为空时应用仍可启动，调用接口会返回明确的配置提示。 */
    private String apiKey;

    /** 工作空间网关地址，SystemOneClient 会再拼接 /v1/systemone。 */
    private String baseUrl;

    /** 模型名称。 */
    private String model = "decision-model";

    /** 单次请求读取超时。 */
    private Duration timeout = Duration.ofSeconds(30);
}
