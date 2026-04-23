package com.college_advisor.service.graph.state;

import com.college_advisor.service.graph.state.ErrorState.ErrorContext;
import com.college_advisor.service.graph.state.ErrorState.ErrorInfo;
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
        SCHEMA.put("errorContext",      Channels.base(ErrorContext::new));
        SCHEMA.put("nodeHistory",       Channels.appender(ArrayList::new));
        SCHEMA.put("completedTaskIds",  Channels.appender(ArrayList::new));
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
        return this.<String>value("routeDecision").orElse("simple_task");
    }

    public String userInput() {
        return this.<String>value("userInput").orElse("");
    }

    public Plan plan() {
        return this.<Plan>value("plan").orElseGet(() -> new Plan(List.of()));
    }

    public String currentTaskId() {
        return this.<String>value("currentTaskId").orElse("");
    }

    @SuppressWarnings("unchecked")
    public List<String> completedTaskIds() {
        return this.<List<String>>value("completedTaskIds").orElseGet(ArrayList::new);
    }

    public ErrorContext errorContext() {
        return this.<ErrorContext>value("errorContext").orElseGet(ErrorContext::new);
    }

    /** 便捷方法：所有节点的 route() 用 state.currentError() != null 检查错误，不用改 */
    public ErrorInfo currentError() {
        return errorContext().currentError();
    }

}
