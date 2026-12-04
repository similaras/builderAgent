package com.rootdock.agent.project;

public final class ProjectSlug {
    public static final String PATTERN = "[a-z](?:[a-z-]{0,61}[a-z])?";
    public static final String MESSAGE = "projectSlug must contain only lowercase letters and hyphens, start and end with a letter, and be at most 63 characters";

    private ProjectSlug() {}

    public static boolean isValid(String value) {
        return value != null && !value.equals("projects") && !value.equals("deleted") && value.matches(PATTERN);
    }
}
