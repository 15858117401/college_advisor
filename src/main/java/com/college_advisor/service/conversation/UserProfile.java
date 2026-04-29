package com.college_advisor.service.conversation;

import java.util.List;
import java.util.Map;

public record UserProfile(
        String year,
        List<String> completedCourses,
        Map<String, Object> preferences,
        Map<String, Object> schedule,
        Map<String, Object> schedules
) {
    public static UserProfile extracted(String year, List<String> completedCourses,
                                        Map<String, Object> preferences,
                                        Map<String, Object> schedule) {
        return new UserProfile(year, completedCourses, preferences, schedule, null);
    }

    boolean isEmpty() {
        return year == null && completedCourses == null && preferences == null && schedule == null;
    }
}
