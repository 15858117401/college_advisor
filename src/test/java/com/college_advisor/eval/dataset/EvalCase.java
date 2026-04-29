package com.college_advisor.eval.dataset;

/**
 * One evaluation input. expectedRoute is used as a tag in Braintrust for filtering.
 */
public record EvalCase(String expectedRoute, String input) {}
