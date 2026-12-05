package com.rootdock.agent.project;

public final class ProjectSlug {
    public static final String PATTERN = "[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?";
    public static final String MESSAGE = "projectSlug must contain only lowercase letters, digits and hyphens, start and end with a letter or digit, and be at most 63 characters";

    private ProjectSlug() {}

    public static boolean isValid(String value) {
        return value != null && !value.equals("projects") && !value.equals("deleted") && value.matches(PATTERN);
    }
}
