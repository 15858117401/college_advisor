package com.college_advisor.service.graph.nodes.executionNodes.SimpleTaskNode;

import com.college_advisor.service.agent.CollegeAdvisorAgent;
import com.college_advisor.service.graph.state.MainState;
import com.college_advisor.service.tools.CourseDataTools;
import com.college_advisor.service.tools.CourseSectionTools;
import com.college_advisor.service.tools.GraduationTools;
import com.college_advisor.service.tools.ProfessorRatingTools;
import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.service.AiServices;
import org.bsc.langgraph4j.action.NodeAction;

import java.util.Map;

public class SimpleTaskNode implements NodeAction<MainState> {

    private static final String SYSTEM_PROMPT = """
            You are handling a simple factual lookup task.
            The user is asking a straightforward question about courses, prerequisites, sections, or graduation requirements.
            Use the available tools to retrieve the answer directly. Do not over-explain or give unsolicited advice.
            """;

    private final CollegeAdvisorAgent agent;

    /** 生产构造器 */
    public SimpleTaskNode(ChatModel model,
                          CourseDataTools courseData,
                          CourseSectionTools sections,
                          GraduationTools graduation,
                          ProfessorRatingTools profRating) {
        this.agent = AiServices.builder(CollegeAdvisorAgent.class)
                .chatModel(model)
                .tools(courseData, sections, graduation, profRating)
                .systemMessageProvider(id -> SYSTEM_PROMPT)
                .build();
    }

    /** 骨架 / 测试用无参构造器 */
    public SimpleTaskNode() {
        this.agent = null;
    }

    @Override
    public Map<String, Object> apply(MainState state) throws Exception {
        System.out.println("[simple_task] executing");

        if (agent == null) {
            return Map.of(
                    "response",    "stub: simple_task 回复",
                    "nodeHistory", "simple_task"
            );
        }

        String result = agent.chat(state.userInput());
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
