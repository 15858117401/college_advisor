package com.college_advisor.service.tools;

import dev.langchain4j.agent.tool.P;
import dev.langchain4j.agent.tool.Tool;

/**
 * Explicit termination signal for ReAct agents.
 * Gives the LLM a clean exit point instead of spinning to the tool call limit.
 */
public class TerminateTool {

    @Tool("Call this to end your reasoning. Use it in exactly two cases: " +
          "(1) You have reached a final answer — pass your complete answer as the reason. " +
          "(2) No available tool can answer the question — pass an explanation of why. " +
          "Do NOT continue calling other tools after you have your answer. Terminate immediately.")
    public String terminate(@P("Final answer or reason for stopping") String reason) {
        return reason;
    }
}
