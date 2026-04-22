package com.college_advisor.service.graph.state.ErrorState;

import com.college_advisor.service.graph.state.PlanContext;
import com.college_advisor.service.graph.state.ReactContext;
import org.bsc.langgraph4j.state.AgentState;
import org.bsc.langgraph4j.state.Channel;
import org.bsc.langgraph4j.state.Channels;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class MainState extends AgentState {

    public static final Map<String, Channel<?>> SCHEMA;

    static {
        SCHEMA = new HashMap<>();
        SCHEMA.put("errorContext",  Channels.base(ErrorContext::new));
        SCHEMA.put("nodeHistory",   Channels.appender(ArrayList::new));
        SCHEMA.put("reactContext",  Channels.base(ReactContext::new));
        SCHEMA.put("planContext",   Channels.base(PlanContext::new));
    }

    public MainState(Map<String, Object> initData) {
        super(initData);
    }

    @SuppressWarnings("unchecked")
    public List<String> nodeHistory() {
        return this.<List<String>>value("nodeHistory").orElseGet(ArrayList::new);
    }

    public String response() {
        return this.<String>value("response").orElse("");
    }

    public String routeDecision() {
        return this.<String>value("routeDecision").orElse("react_agent");
    }

    public String executionStatus() {
        return this.<String>value("executionStatus").orElse("");
    }

    public String userInput() {
        return this.<String>value("userInput").orElse("");
    }

    public ErrorContext errorContext() {
        return this.<ErrorContext>value("errorContext").orElseGet(ErrorContext::new);
    }

    /** 便捷方法：所有节点的 route() 用 state.currentError() != null 检查错误，不用改 */
    public ErrorInfo currentError() {
        return errorContext().currentError();
    }

    public ReactContext reactContext() {
        return this.<ReactContext>value("reactContext").orElseGet(ReactContext::new);
    }

    public PlanContext planContext() {
        return this.<PlanContext>value("planContext").orElseGet(PlanContext::new);
    }
}
