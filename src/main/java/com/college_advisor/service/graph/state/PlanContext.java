package com.college_advisor.service.graph.state;

import java.io.Serializable;

/**
 * Plan 路径专用上下文占位（BuildSinglePlan / Planner 路径）。
 * 将来实现 Planner 时在此添加字段，不影响 ReactContext。
 */
public record PlanContext() implements Serializable {
    // 占位，将来添加：plan、results、executionStatus 等
}
