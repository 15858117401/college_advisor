package com.college_advisor.service.tools;

import java.util.Map;

public interface Tool {
    String name();
    String description();
    Map<String, Object> parametersSchema();
    String execute(Map<String, Object> args) throws Exception;
}
