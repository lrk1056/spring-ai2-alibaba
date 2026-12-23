package com.lrk.controller;

import cn.hutool.core.util.StrUtil;
import com.alibaba.cloud.ai.graph.CompiledGraph;
import com.alibaba.cloud.ai.graph.OverAllState;
import com.lrk.config.Nl2SqlGraphConfig;
import com.lrk.model.Nl2SqlResult;
import com.lrk.service.Nl2SqlService;
import jakarta.annotation.Resource;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * NL2SQL 查询接口：simple 为顺序调用，chat 为 StateGraph 编排，两条链路结果结构一致。
 * 入参只有问题一个字段，直接用 @RequestParam 传递，不再单独定义请求模型类。
 */
@RestController
@RequestMapping("/nl2sql")
public class Nl2SqlController {

    @Resource
    private Nl2SqlService nl2SqlService;

    @Resource
    private CompiledGraph nl2SqlGraph;

    /** 顺序链路：召回 -> 生成 -> 执行 -> 总结 */
    @PostMapping("/simple")
    public Nl2SqlResult simple(@RequestParam String question) {
        return nl2SqlService.nl2sql(StrUtil.nullToEmpty(question));
    }

    /** 图编排链路：节点与顺序链路一致，状态在 OverAllState 中传递 */
    @PostMapping("/chat")
    public Nl2SqlResult chat(@RequestParam String question) {
        long start = System.currentTimeMillis();
        OverAllState state = nl2SqlGraph
                .invoke(Map.of(Nl2SqlGraphConfig.KEY_QUESTION, StrUtil.nullToEmpty(question)))
                .orElseThrow(() -> new IllegalStateException("图执行结束但没有返回状态"));

        Nl2SqlResult result = state.value(Nl2SqlGraphConfig.KEY_RESULT)
                .map(Nl2SqlResult.class::cast)
                .orElseThrow(() -> new IllegalStateException("图执行结束但没有返回 result"));
        result.setElapsedMs(System.currentTimeMillis() - start);
        return result;
    }
}
