package com.lrk.agent.voice.support;

import com.alibaba.cloud.ai.graph.NodeOutput;
import com.alibaba.cloud.ai.graph.OverAllState;
import java.util.List;
import java.util.Optional;
import org.springframework.ai.chat.messages.Message;

/**
 * Agent 通用工具：统一返回值提取、API Key 鉴权失败识别与异常信息友好化。
 * 放在本模块 support 包中，各示例模块相互独立、各自持有一份。
 */
public final class AgentSupport {

    private AgentSupport() {
    }

    /** 未配置或配置错误的 DashScope API Key 时的统一提示 */
    public static final String API_KEY_HINT = "请检查环境变量 AI_DASHSCOPE_API_KEY 是否已正确配置（模型调用返回 401 InvalidApiKey）";

    /**
     * 从节点输出中提取最终文本答案：不同 Agent 的输出键不同（output / messages），在这里统一兼容。
     */
    public static String extractText(NodeOutput output) {
        if (output == null) {
            return "没有生成任何回答";
        }
        OverAllState state = output.state();
        Optional<Object> outputValue = state.value("output");
        if (outputValue.isPresent() && outputValue.get() != null) {
            return String.valueOf(outputValue.get());
        }
        Optional<List<Message>> messages = state.value("messages");
        if (messages.isPresent() && !messages.get().isEmpty()) {
            Message last = messages.get().get(messages.get().size() - 1);
            return last.getText();
        }
        return state.toString();
    }

    /**
     * 判断 Agent 返回文本是否为模型鉴权失败（框架会把异常包装成文本返回）。
     */
    public static boolean isApiKeyError(String answer) {
        if (answer == null) {
            return false;
        }
        return answer.contains("InvalidApiKey") || answer.contains("Invalid API-key") || answer.contains("HTTP 401");
    }

    /**
     * 把异常信息转换为对使用者友好的提示：API Key 相关错误统一给出配置指引，其余返回原始异常信息。
     */
    public static String friendlyMessage(Throwable e) {
        String msg = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
        if (msg.contains("401") || msg.contains("api-key") || msg.contains("API key")
                || msg.contains("Unauthorized") || msg.contains("InvalidApiKey")) {
            return "请检查环境变量 AI_DASHSCOPE_API_KEY 是否已正确配置";
        }
        return msg;
    }
}
