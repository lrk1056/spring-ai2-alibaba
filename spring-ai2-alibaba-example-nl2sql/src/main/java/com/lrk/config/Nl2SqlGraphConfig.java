package com.lrk.config;

import cn.hutool.core.util.StrUtil;
import com.alibaba.cloud.ai.graph.CompiledGraph;
import com.alibaba.cloud.ai.graph.KeyStrategy;
import com.alibaba.cloud.ai.graph.KeyStrategyFactory;
import com.alibaba.cloud.ai.graph.KeyStrategyFactoryBuilder;
import com.alibaba.cloud.ai.graph.OverAllState;
import com.alibaba.cloud.ai.graph.StateGraph;
import com.alibaba.cloud.ai.graph.action.AsyncEdgeAction;
import com.alibaba.cloud.ai.graph.action.AsyncNodeAction;
import com.alibaba.cloud.ai.graph.exception.GraphStateException;
import com.lrk.model.Nl2SqlResult;
import com.lrk.service.Nl2SqlService;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;
import java.util.Map;

/**
 * 用 StateGraph 编排 NL2SQL：召回 -> 生成 SQL -> 执行 -> 总结。
 *
 * <p>与「一个方法串到底」相比，图编排把每个阶段的输出显式放进共享状态，
 * 便于单独调试某个节点，也便于在生成失败时直接跳转到失败节点。</p>
 */
@Configuration
public class Nl2SqlGraphConfig {

    public static final String KEY_QUESTION = "question";
    public static final String KEY_SCHEMA = "schema";
    public static final String KEY_EVIDENCE = "evidence";
    public static final String KEY_SQL = "sql";
    public static final String KEY_ROWS = "rows";
    public static final String KEY_ANSWER = "answer";
    public static final String KEY_ERROR = "error";
    public static final String KEY_RESULT = "result";

    @Bean
    public CompiledGraph nl2SqlGraph(Nl2SqlService nl2SqlService) throws GraphStateException {
        // 所有状态键都按「覆盖」处理：后一个节点写同名键即替换前值
        KeyStrategyFactory keyStrategyFactory = new KeyStrategyFactoryBuilder()
                .defaultStrategy(KeyStrategy.REPLACE)
                .build();

        return new StateGraph("nl2sql", keyStrategyFactory)
                // 1. 召回：把问题语义相关的表结构与业务知识拼成上下文
                .addNode("recall", AsyncNodeAction.node_async(state -> {
                    String question = state.value(KEY_QUESTION, String.class).orElse("");
                    return Map.of(
                            KEY_SCHEMA, nl2SqlService.recallSchema(question),       // 召回表结构
                            KEY_EVIDENCE, nl2SqlService.recallEvidence(question));  // 召回业务知识
                }))

                // 2. 生成：模型只输出一条 SELECT
                .addNode("generate", AsyncNodeAction.node_async(state -> {
                    String question = state.value(KEY_QUESTION, String.class).orElse("");
                    String schema = state.value(KEY_SCHEMA, String.class).orElse("");
                    String evidence = state.value(KEY_EVIDENCE, String.class).orElse("");
                    return Map.of(KEY_SQL, nl2SqlService.generateSql(question, schema, evidence));
                }))

                // 3. 执行：只放行 SELECT，最多返回 200 行
                .addNode("execute", AsyncNodeAction.node_async(state -> {
                    String sql = state.value(KEY_SQL, String.class).orElse("");
                    try {
                        return Map.of(KEY_ROWS, nl2SqlService.execute(sql));
                    }
                    catch (Exception e) {
                        return Map.of(KEY_ERROR, StrUtil.blankToDefault(e.getMessage(), "SQL 执行失败"));
                    }
                }))

                // 4. 总结：把结果行交给模型解读
                .addNode("answer", AsyncNodeAction.node_async(state -> {
                    String question = state.value(KEY_QUESTION, String.class).orElse("");
                    String sql = state.value(KEY_SQL, String.class).orElse("");
                    List<Map<String, Object>> rows = rowsOf(state);
                    String answer = nl2SqlService.summarize(question, sql, rows);
                    return Map.of(KEY_ANSWER, answer, KEY_RESULT, resultOf(state, sql, rows, answer));
                }))

                // 5. 失败：SQL 为空或执行报错时返回可读原因
                .addNode("fail", AsyncNodeAction.node_async(state -> Map.of(
                        KEY_RESULT, Nl2SqlResult.builder()
                                .question(state.value(KEY_QUESTION, String.class).orElse(""))
                                .sql(state.value(KEY_SQL, String.class).orElse(""))
                                .columns(List.of())
                                .rows(List.of())
                                .rowCount(0)
                                .answer("未能生成可执行 SQL：" + state.value(KEY_ERROR, String.class).orElse("模型没有返回 SELECT 语句"))
                                .build())))

                .addEdge(StateGraph.START, "recall")
                .addEdge("recall", "generate")
                .addConditionalEdges("generate",
                        AsyncEdgeAction.edge_async(state -> StrUtil.startWithIgnoreCase(StrUtil.trim(state.value(KEY_SQL, String.class).orElse("")), "select") ? "ok" : "fail"),
                        Map.of("ok", "execute", "fail", "fail"))
                .addConditionalEdges("execute",
                        AsyncEdgeAction.edge_async(state -> state.value(KEY_ERROR).isPresent() ? "fail" : "ok"),
                        Map.of("ok", "answer", "fail", "fail"))
                .addEdge("answer", StateGraph.END)
                .addEdge("fail", StateGraph.END)
                .compile();
    }

    @SuppressWarnings("unchecked")
    private static List<Map<String, Object>> rowsOf(OverAllState state) {
        return state.value(KEY_ROWS, List.class)
                .map(rows -> (List<Map<String, Object>>) rows)
                .orElse(List.of());
    }

    /** 汇总图状态，返回给调用方；耗时由 Controller 侧补齐意义不大，这里只给行数相关结果 */
    private static Nl2SqlResult resultOf(OverAllState state, String sql, List<Map<String, Object>> rows, String answer) {
        List<String> columns = rows.isEmpty() ? List.of() : rows.get(0).keySet().stream().toList();
        return Nl2SqlResult.builder()
                .question(state.value(KEY_QUESTION, String.class).orElse(""))
                .sql(sql)
                .columns(columns)
                .rows(rows)
                .rowCount(rows.size())
                .answer(answer)
                .build();
    }
}
