package dev.drizzql.demo.spring;

import java.util.List;

public final class ProjectGraph {
    private ProjectGraph() {
    }

    public record Project(String tenantId, long id, String name) {
    }

    public record Task(String tenantId, long id, long projectId, Long assigneeId, String title) {
    }

    public record User(String tenantId, long id, String name) {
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

    public record CreateTask(long projectId, String title, Long assigneeId) {
    }
}
