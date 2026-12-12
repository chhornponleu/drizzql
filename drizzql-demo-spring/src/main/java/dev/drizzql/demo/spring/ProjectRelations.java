package dev.drizzql.demo.spring;

import dev.drizzql.repository.RepositoryRelation;

public final class ProjectRelations {
    public static final RepositoryRelation<ProjectGraph.Task, ProjectGraph.User> ASSIGNEE =
            RepositoryRelation.of(
                    ProjectGraph.Task.class,
                    Schema.Tasks.ASSIGNEE,
                    ProjectGraph.User.class);

    public static final RepositoryRelation<ProjectGraph.Project, ProjectGraph.Task> TASKS =
            RepositoryRelation.of(
                    ProjectGraph.Project.class,
                    Schema.Projects.TASKS,
                    ProjectGraph.Task.class)
                    .select(
                            Schema.Tasks.TENANT_ID,
                            Schema.Tasks.ID,
                            Schema.Tasks.PROJECT_ID,
                            Schema.Tasks.ASSIGNEE_ID,
                            Schema.Tasks.TITLE)
                    .orderBy(Schema.Tasks.ID.asc())
                    .with(ASSIGNEE);

    public static final RepositoryRelation<ProjectGraph.Project, ProjectGraph.User> MEMBERS =
            RepositoryRelation.of(
                    ProjectGraph.Project.class,
                    Schema.Projects.MEMBERS,
                    ProjectGraph.User.class);

    private ProjectRelations() {
    }
}
