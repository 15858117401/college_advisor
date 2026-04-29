package com.college_advisor.eval.dataset;

import java.util.List;

/**
 * Fixed evaluation dataset. Inputs are taken from the existing full-pipeline LLM tests.
 * Add cases here as you add new test inputs to RouterLlmTest.
 */
public final class EvalDataset {

    private EvalDataset() {}

    public static final List<EvalCase> CASES = List.of(

        // ── clarify (3 cases) ────────────────────────────────────────────────
        new EvalCase("clarify", "Help me"),
        new EvalCase("clarify", "I am a junior in the STAT major. What should I take next?"),
        new EvalCase("clarify", "What is 2 + 2?"),

        // ── simple_task (3 cases) ────────────────────────────────────────────
        new EvalCase("simple_task", "What is STAT 432?"),
        new EvalCase("simple_task", "What are the prerequisites for STAT 425?"),
        new EvalCase("simple_task", "What do people say about STAT 432 on Reddit?"),

        // ── build_single_plan — recommender (2 cases) ────────────────────────
        new EvalCase("build_single_plan",
            "I am a sophomore in the STAT major and I have completed STAT 100 and STAT 200. "
            + "Recommend me 3 courses for next semester."),
        new EvalCase("build_single_plan",
            "I want to go to grad school in statistics. I am a junior in the STAT major "
            + "and have completed STAT 200, STAT 400, and STAT 410. What courses should I prioritize?"),

        // ── build_single_plan — scheduler (1 case) ───────────────────────────
        new EvalCase("build_single_plan",
            "I am a junior in the STAT major and I want to take STAT 400 and STAT 432 "
            + "next semester. Help me build a schedule that avoids Friday classes."),

        // ── planner (2 cases) ────────────────────────────────────────────────
        new EvalCase("planner",
            "I am a sophomore in the STAT major and have completed STAT 100 and STAT 107. "
            + "Recommend me courses for next semester, then build me a schedule around them."),
        new EvalCase("planner",
            "I am a junior in the STAT major and have completed STAT 200, STAT 400, and STAT 410. "
            + "First recommend the 2-3 courses I should take next semester to fill my prerequisite gaps, "
            + "then separately map out a semester-by-semester degree plan for my remaining 2 years.")
    );
}
