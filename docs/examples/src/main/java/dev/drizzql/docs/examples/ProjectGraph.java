package dev.drizzql.docs.examples;

import java.util.List;

public final class ProjectGraph {
    private ProjectGraph() {
    }

    public record Project(String tenantId, long id, String name) {
    }

    public record User(String tenantId, long id, String name) {
    }

    public record Task(
            String tenantId,
            long id,
            long projectId,
            Long assigneeId,
            String title) {
    }

    public record Member(String tenantId, long projectId, long userId) {
    }

    public record ProjectView(
            String tenantId,
            long id,
            String name,
            List<TaskView> tasks,
            List<User> members) {
    }

    public record TaskView(long id, String title, User assignee) {
    }
}
