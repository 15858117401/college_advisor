package com.college_advisor.service.graph.nodes.executionNodes.SimpleTaskNode;

import com.college_advisor.service.agent.ReactAgent;
import com.college_advisor.service.graph.state.MainState;
import com.college_advisor.service.tools.ToolRegistry;
import org.bsc.langgraph4j.action.NodeAction;

import java.util.Map;

public class SimpleTaskNode implements NodeAction<MainState> {

    private static final String SYSTEM_PROMPT = """
            You are handling a simple factual lookup task.
            The user is asking a straightforward question about courses, prerequisites, sections, or graduation requirements.
            Use the available tools to retrieve the answer directly. Do not over-explain or give unsolicited advice.
            """;

    private final ReactAgent reactAgent;
    private final ToolRegistry toolRegistry;

    /** 生产构造器 */
    public SimpleTaskNode(ReactAgent reactAgent, ToolRegistry toolRegistry) {
        this.reactAgent   = reactAgent;
        this.toolRegistry = toolRegistry;
    }

    /** 骨架 / 测试用无参构造器 */
    public SimpleTaskNode() {
        this(null, null);
    }

    @Override
    public Map<String, Object> apply(MainState state) throws Exception {
        System.out.println("[simple_task] executing");

        if (reactAgent == null) {
            return Map.of(
                    "response",    "stub: simple_task 回复",
                    "nodeHistory", "simple_task"
            );
        }

        String result = reactAgent.run(state.userInput(), toolRegistry.all(), SYSTEM_PROMPT);
        return Map.of(
                "response",    result,
                "nodeHistory", "simple_task"
        );
    }

    public String route(MainState state) throws Exception {
        if (state.currentError() != null) return "error_handler";
        return "output";
    }
}
