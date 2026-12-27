package com.lrk.agent.core.sql;

import com.alibaba.cloud.ai.graph.agent.ReactAgent;
import com.lrk.agent.core.sql.tools.ExecuteQueryTool;
import com.lrk.agent.core.sql.tools.GetSchemaTool;
import com.lrk.agent.core.sql.tools.ListTablesTool;
import com.lrk.agent.core.sql.tools.QueryCheckerTool;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.method.MethodToolCallbackProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 课程25：SQL Agent（NL2SQL）示例配置。
 * <p>
 * 工具链：list_tables → get_schema → check_sql → execute_query，
 * 模型按流程自助完成「自然语言 → 只读 SQL → 结果总结」。
 */
@Slf4j
@Configuration
public class SqlAgentConfig {

    @Bean
    public ReactAgent sqlAgent(ChatModel chatModel, ListTablesTool listTablesTool, GetSchemaTool getSchemaTool, QueryCheckerTool queryCheckerTool, ExecuteQueryTool executeQueryTool) {
        ToolCallback[] tools = MethodToolCallbackProvider.builder()
                .toolObjects(listTablesTool, getSchemaTool, queryCheckerTool, executeQueryTool)
                .build()
                .getToolCallbacks();
        log.info("初始化 SQL Agent，注册工具数量：{}", tools.length);

        return ReactAgent.builder()
                .name("sqlAgent")
                .description("可以通过只读 SQL 查询 H2 电商演示库的数据分析助手")
                .instruction("""
                        你是一个数据分析助手，可以通过只读 SQL 查询电商演示数据库（H2）。
                        工作流程（必须遵守）：
                        1. 不确定有哪些表时，先调用 list_tables。
                        2. 查询前先用 get_schema 确认字段名和类型，不要凭空猜测字段。
                        3. 写好 SQL 后先调用 check_sql 校验，校验通过再调用 execute_query。
                        4. 只允许 SELECT 查询，禁止任何写操作。
                        5. 最后用中文简洁总结查询结果，并附上你执行的 SQL。
                        """)
                .model(chatModel)
                .tools(tools)
                .enableLogging(true)    // 开启日志，方便调试
                .build();
    }
}
