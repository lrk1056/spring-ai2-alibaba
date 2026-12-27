package com.lrk.agent.graph.controller;

import cn.hutool.core.util.StrUtil;
import com.alibaba.cloud.ai.agent.studio.loader.GraphLoader;
import com.alibaba.cloud.ai.graph.CompiledGraph;
import com.alibaba.cloud.ai.graph.GraphRepresentation;
import com.lrk.agent.graph.model.GraphItem;
import com.lrk.agent.graph.model.GraphView;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;

/**
 * 课程27：图结构可视化接口。
 * <p>
 * 复用 Studio 自动装配的 GraphLoader 查找容器中的 CompiledGraph bean，
 * 再通过 CompiledGraph.getGraph(GraphRepresentation.Type) 导出 Mermaid / PlantUML 文本。
 */
@RestController
@RequestMapping("/graph")
@Slf4j
public class GraphExportController {

    /** 图名称 → 中文说明，供前端列表展示 */
    private static final Map<String, String> GRAPH_DESCRIPTIONS = Map.of(
            "article_workflow", "自建 StateGraph：提纲 → 初稿 → 审校（条件边）→ 修订",
            "mermaid_react_agent", "ReactAgent：ReAct 循环（agent ↔ tools）",
            "article_agent", "SequentialAgent：outline_agent → writer_agent 顺序编排");

    @Resource
    private GraphLoader graphLoader;

    /**
     * 列出容器中所有 CompiledGraph bean（与 Studio 的 /list-graphs 一致，附带中文说明）。
     */
    @GetMapping("/list")
    public List<GraphItem> list() {
        List<GraphItem> graphs = graphLoader.listGraphs().stream()
                .map(name -> new GraphItem(name, GRAPH_DESCRIPTIONS.getOrDefault(name, "未登记说明的图")))
                .toList();
        log.info("[Graph] 图列表：{}", graphs);
        return graphs;
    }

    /**
     * 导出指定图的文本表示：type 支持 MERMAID（默认）与 PLANTUML。
     */
    @GetMapping("/representation")
    public GraphView representation(@RequestParam String name, @RequestParam(required = false, defaultValue = "MERMAID") String type) {
        String graphType = StrUtil.blankToDefault(type, "MERMAID").toUpperCase();
        GraphRepresentation.Type representationType;
        try {
            representationType = GraphRepresentation.Type.valueOf(graphType);
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "不支持的图格式：" + type + "（可选 MERMAID / PLANTUML）");
        }

        CompiledGraph graph;
        try {
            graph = graphLoader.loadGraph(name);
        } catch (NoSuchElementException e) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "图不存在：" + name);
        }

        String title = graph.stateGraph != null ? graph.stateGraph.getName() : name;
        GraphRepresentation representation = graph.getGraph(representationType, title);
        log.info("[Graph] 导出 {} 图：{}（{} 字符）", representationType, name, representation.content().length());
        return new GraphView(name, representationType.name(), representation.content());
    }
}
