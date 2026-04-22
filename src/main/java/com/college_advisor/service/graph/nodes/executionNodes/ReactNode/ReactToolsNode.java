package com.college_advisor.service.graph.nodes.executionNodes.ReactNode;

import com.college_advisor.service.graph.state.ConversationMessage;
import com.college_advisor.service.graph.state.ErrorState.MainState;
import com.college_advisor.service.graph.state.Part;
import com.college_advisor.service.graph.state.ReactContext;
import com.college_advisor.service.graph.state.ReactRound;
import com.college_advisor.service.tools.ToolRegistry;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.bsc.langgraph4j.action.NodeAction;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public class ReactToolsNode implements NodeAction<MainState> {

    private final ToolRegistry toolRegistry;
    private final ObjectMapper mapper = new ObjectMapper();

    /** 生产构造器 */
    public ReactToolsNode(ToolRegistry toolRegistry) {
        this.toolRegistry = toolRegistry;
    }

    /** 骨架 / 测试用无参构造器 */
    public ReactToolsNode() {
        this(null);
    }

    @Override
    public Map<String, Object> apply(MainState state) throws Exception {
        System.out.println("[react_tools] executing");

        // ── 骨架模式（无 toolRegistry）─────────────────────────────────
        if (toolRegistry == null) {
            return Map.of("nodeHistory", "react_tools");
        }

        // ── 生产模式 ────────────────────────────────────────────────────
        ReactContext ctx = state.reactContext();
        ReactRound currentRound = ctx.currentRound();
        List<Part> functionCallParts = currentRound.lastFunctionCallParts();

        List<Part> responseParts = new ArrayList<>();
        for (Part callPart : functionCallParts) {
            try {
                @SuppressWarnings("unchecked")
                Map<String, Object> args = mapper.readValue(callPart.content(), Map.class);
                String result = toolRegistry.get(callPart.name()).execute(args);
                responseParts.add(Part.functionResponse(callPart.name(), result));
                System.out.println("[react_tools] executed: " + callPart.name());
            } catch (Exception e) {
                throw new RuntimeException(
                    "Tool execution failed [" + callPart.name() + "]: " + e.getMessage(), e);
            }
        }

        // 将所有 tool 结果打包成一条 user 消息
        ConversationMessage toolResultMsg = ConversationMessage.userWithParts(responseParts);
        currentRound = currentRound.appendMessage(toolResultMsg);
        ctx = ctx.updateCurrentRound(currentRound);

        return Map.of("reactContext", ctx, "nodeHistory", "react_tools");
    }

    public String route(MainState state) throws Exception {
        if (state.currentError() != null) return "error_handler";
        return "react_agent";
    }
}
