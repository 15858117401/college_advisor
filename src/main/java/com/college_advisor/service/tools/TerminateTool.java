package com.college_advisor.service.tools;

import dev.langchain4j.agent.tool.P;
import dev.langchain4j.agent.tool.Tool;

/**
 * Explicit termination signal for ReAct agents.
 * Gives the LLM a clean exit point instead of spinning to the tool call limit.
 */
public class TerminateTool {

    @Tool("Call this AFTER you have written your complete answer as plain text. " +
          "Pass a brief summary or 'done' as the reason — do NOT put your full answer here. " +
          "Use it in exactly two cases: " +
          "(1) You have written your final answer as text — call terminate('done'). " +
          "(2) No available tool can answer the question — call terminate('reason why not'). " +
          "Do NOT continue calling other tools after you have your answer.")
    public String terminate(@P("Brief summary or 'done' — NOT your full answer") String reason) {
        return reason;
    }
}
