package com.college_advisor.service.graph;

import com.college_advisor.service.graph.client.GeminiAgentClient;
import com.college_advisor.service.graph.client.GeminiRouterClient;
import com.college_advisor.service.graph.nodes.*;
import com.college_advisor.service.tools.ToolRegistry;
import com.college_advisor.service.graph.nodes.error.ErrorHandlerNode;
import com.college_advisor.service.graph.nodes.error.FatalErrorNode;
import com.college_advisor.service.graph.nodes.executionNodes.PlanNode.BuildSinglePlanNode.BuildSinglePlanNode;
import com.college_advisor.service.graph.nodes.executionNodes.ClarifyNode.ClarifyNode;
import com.college_advisor.service.graph.nodes.executionNodes.PlanNode.ExecutionSubGraphNode.ExecutionSubgraphNode;
import com.college_advisor.service.graph.nodes.executionNodes.PlanNode.PlannerNode.PlannerNode;
import com.college_advisor.service.graph.nodes.executionNodes.ReactNode.ReactAgentNode;
import com.college_advisor.service.graph.nodes.executionNodes.ReactNode.ReactToolsNode;
import com.college_advisor.service.graph.nodes.routerNode.RouterNode;
import com.college_advisor.service.graph.state.ErrorState.MainState;
import org.bsc.langgraph4j.CompiledGraph;
import org.bsc.langgraph4j.StateGraph;

import java.util.Map;

import static org.bsc.langgraph4j.StateGraph.END;
import static org.bsc.langgraph4j.StateGraph.START;
import static org.bsc.langgraph4j.action.AsyncEdgeAction.edge_async;
import static org.bsc.langgraph4j.action.AsyncNodeAction.node_async;

public class ParentGraph {

    public static CompiledGraph<MainState> build() throws Exception {
        return build("react_agent");
    }

    /** Production mode — uses LLM-based routing + ReAct execution via Gemini */
    public static CompiledGraph<MainState> build(
            GeminiRouterClient routerClient,
            GeminiAgentClient agentClient,
            ToolRegistry toolRegistry) throws Exception {

        var router      = new RouterNode(routerClient);
        var clarify     = new ClarifyNode(agentClient);
        var reactAgent  = new ReactAgentNode(agentClient, toolRegistry);
        var reactTools  = new ReactToolsNode(toolRegistry);
        var buildSingle = new BuildSinglePlanNode();
        var planner     = new PlannerNode();
        var execSub     = new ExecutionSubgraphNode();
        var errHandler  = new ErrorHandlerNode();
        var fatalErr    = new FatalErrorNode();
        var output      = new OutputNode();

        return new StateGraph<>(MainState.SCHEMA, MainState::new)
                .addNode("router",              node_async(router))
                .addNode("clarify",             node_async(clarify))
                .addNode("react_agent",         node_async(reactAgent))
                .addNode("react_tools",         node_async(reactTools))
                .addNode("build_single_plan",   node_async(buildSingle))
                .addNode("planner",             node_async(planner))
                .addNode("execution_subgraph",  node_async(execSub))
                .addNode("error_handler",       node_async(errHandler))
                .addNode("fatal_error",         node_async(fatalErr))
                .addNode("output",              node_async(output))
                .addEdge(START, "router")
                .addConditionalEdges("router", edge_async(router::route),
                        Map.of("clarify",           "clarify",
                               "react_agent",        "react_agent",
                               "build_single_plan",  "build_single_plan",
                               "planner",            "planner",
                               "error_handler",      "error_handler"))
                .addConditionalEdges("clarify", edge_async(clarify::route),
                        Map.of("output",        "output",
                               "error_handler", "error_handler"))
                .addConditionalEdges("react_agent", edge_async(reactAgent::route),
                        Map.of("output",        "output",
                               "react_tools",   "react_tools",
                               "error_handler", "error_handler"))
                .addConditionalEdges("react_tools", edge_async(reactTools::route),
                        Map.of("react_agent",   "react_agent",
                               "error_handler", "error_handler"))
                .addConditionalEdges("build_single_plan", edge_async(buildSingle::route),
                        Map.of("execution_subgraph", "execution_subgraph",
                               "error_handler",      "error_handler"))
                .addConditionalEdges("planner", edge_async(planner::route),
                        Map.of("execution_subgraph", "execution_subgraph",
                               "error_handler",      "error_handler"))
                .addConditionalEdges("execution_subgraph", edge_async(execSub::route),
                        Map.of("output",        "output",
                               "error_handler", "error_handler"))
                .addConditionalEdges("error_handler", edge_async(errHandler::route),
                        Map.of("router",             "router",
                               "react_agent",        "react_agent",
                               "react_tools",        "react_tools",
                               "build_single_plan",  "build_single_plan",
                               "planner",            "planner",
                               "execution_subgraph", "execution_subgraph",
                               "output",             "output",
                               "fatal_error",        "fatal_error"))
                .addEdge("output",      END)
                .addEdge("fatal_error", END)
                .compile();
    }

    /** @deprecated Use {@link #build(GeminiRouterClient, GeminiAgentClient, ToolRegistry)} instead */
    @Deprecated
    public static CompiledGraph<MainState> build(GeminiRouterClient client) throws Exception {
        var router      = new RouterNode(client);
        var clarify     = new ClarifyNode();
        var reactAgent  = new ReactAgentNode();
        var reactTools  = new ReactToolsNode();
        var buildSingle = new BuildSinglePlanNode();
        var planner     = new PlannerNode();
        var execSub     = new ExecutionSubgraphNode();
        var errHandler  = new ErrorHandlerNode();
        var fatalErr    = new FatalErrorNode();
        var output      = new OutputNode();

        return new StateGraph<>(MainState.SCHEMA, MainState::new)
                .addNode("router",              node_async(router))
                .addNode("clarify",             node_async(clarify))
                .addNode("react_agent",         node_async(reactAgent))
                .addNode("react_tools",         node_async(reactTools))
                .addNode("build_single_plan",   node_async(buildSingle))
                .addNode("planner",             node_async(planner))
                .addNode("execution_subgraph",  node_async(execSub))
                .addNode("error_handler",       node_async(errHandler))
                .addNode("fatal_error",         node_async(fatalErr))
                .addNode("output",              node_async(output))
                .addEdge(START, "router")
                .addConditionalEdges("router", edge_async(router::route),
                        Map.of("clarify",           "clarify",
                               "react_agent",        "react_agent",
                               "build_single_plan",  "build_single_plan",
                               "planner",            "planner",
                               "error_handler",      "error_handler"))
                .addConditionalEdges("clarify", edge_async(clarify::route),
                        Map.of("output",        "output",
                               "error_handler", "error_handler"))
                .addConditionalEdges("react_agent", edge_async(reactAgent::route),
                        Map.of("output",        "output",
                               "react_tools",   "react_tools",
                               "error_handler", "error_handler"))
                .addConditionalEdges("react_tools", edge_async(reactTools::route),
                        Map.of("react_agent",   "react_agent",
                               "error_handler", "error_handler"))
                .addConditionalEdges("build_single_plan", edge_async(buildSingle::route),
                        Map.of("execution_subgraph", "execution_subgraph",
                               "error_handler",      "error_handler"))
                .addConditionalEdges("planner", edge_async(planner::route),
                        Map.of("execution_subgraph", "execution_subgraph",
                               "error_handler",      "error_handler"))
                .addConditionalEdges("execution_subgraph", edge_async(execSub::route),
                        Map.of("output",        "output",
                               "error_handler", "error_handler"))
                .addConditionalEdges("error_handler", edge_async(errHandler::route),
                        Map.of("router",             "router",
                               "react_agent",        "react_agent",
                               "react_tools",        "react_tools",
                               "build_single_plan",  "build_single_plan",
                               "planner",            "planner",
                               "execution_subgraph", "execution_subgraph",
                               "output",             "output",
                               "fatal_error",        "fatal_error"))
                .addEdge("output",      END)
                .addEdge("fatal_error", END)
                .compile();
    }

    /** 测试用：stub router（固定路由）+ 真实 ReactAgentNode/ReactToolsNode */
    public static CompiledGraph<MainState> build(String forceRoute,
                                                  GeminiAgentClient agentClient,
                                                  ToolRegistry toolRegistry) throws Exception {

        var router      = new RouterNode(forceRoute);
        var clarify     = new ClarifyNode(agentClient);
        var reactAgent  = new ReactAgentNode(agentClient, toolRegistry);
        var reactTools  = new ReactToolsNode(toolRegistry);
        var buildSingle = new BuildSinglePlanNode();
        var planner     = new PlannerNode();
        var execSub     = new ExecutionSubgraphNode();
        var errHandler  = new ErrorHandlerNode();
        var fatalErr    = new FatalErrorNode();
        var output      = new OutputNode();

        return new StateGraph<>(MainState.SCHEMA, MainState::new)
                .addNode("router",              node_async(router))
                .addNode("clarify",             node_async(clarify))
                .addNode("react_agent",         node_async(reactAgent))
                .addNode("react_tools",         node_async(reactTools))
                .addNode("build_single_plan",   node_async(buildSingle))
                .addNode("planner",             node_async(planner))
                .addNode("execution_subgraph",  node_async(execSub))
                .addNode("error_handler",       node_async(errHandler))
                .addNode("fatal_error",         node_async(fatalErr))
                .addNode("output",              node_async(output))
                .addEdge(START, "router")
                .addConditionalEdges("router", edge_async(router::route),
                        Map.of("clarify",           "clarify",
                               "react_agent",        "react_agent",
                               "build_single_plan",  "build_single_plan",
                               "planner",            "planner",
                               "error_handler",      "error_handler"))
                .addConditionalEdges("clarify", edge_async(clarify::route),
                        Map.of("output",        "output",
                               "error_handler", "error_handler"))
                .addConditionalEdges("react_agent", edge_async(reactAgent::route),
                        Map.of("output",        "output",
                               "react_tools",   "react_tools",
                               "error_handler", "error_handler"))
                .addConditionalEdges("react_tools", edge_async(reactTools::route),
                        Map.of("react_agent",   "react_agent",
                               "error_handler", "error_handler"))
                .addConditionalEdges("build_single_plan", edge_async(buildSingle::route),
                        Map.of("execution_subgraph", "execution_subgraph",
                               "error_handler",      "error_handler"))
                .addConditionalEdges("planner", edge_async(planner::route),
                        Map.of("execution_subgraph", "execution_subgraph",
                               "error_handler",      "error_handler"))
                .addConditionalEdges("execution_subgraph", edge_async(execSub::route),
                        Map.of("output",        "output",
                               "error_handler", "error_handler"))
                .addConditionalEdges("error_handler", edge_async(errHandler::route),
                        Map.of("router",             "router",
                               "react_agent",        "react_agent",
                               "react_tools",        "react_tools",
                               "build_single_plan",  "build_single_plan",
                               "planner",            "planner",
                               "execution_subgraph", "execution_subgraph",
                               "output",             "output",
                               "fatal_error",        "fatal_error"))
                .addEdge("output",      END)
                .addEdge("fatal_error", END)
                .compile();
    }

    /** 测试用：指定 router 的固定路由决策（stub react nodes） */
    public static CompiledGraph<MainState> build(String forceRoute) throws Exception {

        var router      = new RouterNode(forceRoute);
        var clarify     = new ClarifyNode();
        var reactAgent  = new ReactAgentNode();
        var reactTools  = new ReactToolsNode();
        var buildSingle = new BuildSinglePlanNode();
        var planner     = new PlannerNode();
        var execSub     = new ExecutionSubgraphNode();
        var errHandler  = new ErrorHandlerNode();
        var fatalErr    = new FatalErrorNode();
        var output      = new OutputNode();

        return new StateGraph<>(MainState.SCHEMA, MainState::new)
                // ── 注册所有节点 ──────────────────────────────────────
                .addNode("router",              node_async(router))
                .addNode("clarify",             node_async(clarify))
                .addNode("react_agent",         node_async(reactAgent))
                .addNode("react_tools",         node_async(reactTools))
                .addNode("build_single_plan",   node_async(buildSingle))
                .addNode("planner",             node_async(planner))
                .addNode("execution_subgraph",  node_async(execSub))
                .addNode("error_handler",       node_async(errHandler))
                .addNode("fatal_error",         node_async(fatalErr))
                .addNode("output",              node_async(output))

                // ── START ─────────────────────────────────────────────
                .addEdge(START, "router")

                // ── router → 4 路分流（含 error 检查） ─────────────────
                // 可能的返回值：clarify / react_agent / build_single_plan / planner / error_handler
                .addConditionalEdges("router", edge_async(router::route),
                        Map.of("clarify",           "clarify",
                               "react_agent",        "react_agent",
                               "build_single_plan",  "build_single_plan",
                               "planner",            "planner",
                               "error_handler",      "error_handler"))

                // ── clarify → output（含 error 检查） ──────────────────
                .addConditionalEdges("clarify", edge_async(clarify::route),
                        Map.of("output",        "output",
                               "error_handler", "error_handler"))

                // ── ReAct 循环 ─────────────────────────────────────────
                // react_agent → output（stub 固定）或 react_tools，含 error
                .addConditionalEdges("react_agent", edge_async(reactAgent::route),
                        Map.of("output",        "output",
                               "react_tools",   "react_tools",
                               "error_handler", "error_handler"))
                // react_tools 执行完回到 react_agent（含 error 检查）
                .addConditionalEdges("react_tools", edge_async(reactTools::route),
                        Map.of("react_agent",   "react_agent",
                               "error_handler", "error_handler"))

                // ── plan 节点 → execution_subgraph（含 error 检查）─────
                .addConditionalEdges("build_single_plan", edge_async(buildSingle::route),
                        Map.of("execution_subgraph", "execution_subgraph",
                               "error_handler",      "error_handler"))
                .addConditionalEdges("planner", edge_async(planner::route),
                        Map.of("execution_subgraph", "execution_subgraph",
                               "error_handler",      "error_handler"))

                // ── execution_subgraph 状态分流 ────────────────────────
                .addConditionalEdges("execution_subgraph", edge_async(execSub::route),
                        Map.of("output",        "output",
                               "error_handler", "error_handler"))

                // ── error_handler 出路 ─────────────────────────────────
                .addConditionalEdges("error_handler", edge_async(errHandler::route),
                        Map.of("router",             "router",
                               "react_agent",        "react_agent",
                               "react_tools",        "react_tools",
                               "build_single_plan",  "build_single_plan",
                               "planner",            "planner",
                               "execution_subgraph", "execution_subgraph",
                               "output",             "output",
                               "fatal_error",        "fatal_error"))

                // ── 收尾普通边 ─────────────────────────────────────────
                .addEdge("output",      END)
                .addEdge("fatal_error", END)

                .compile();
    }
}
