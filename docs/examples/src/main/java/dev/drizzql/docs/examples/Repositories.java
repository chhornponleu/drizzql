package dev.drizzql.docs.examples;

import dev.drizzql.jdbc.Drizzql;
import dev.drizzql.repository.DrizzqlRepository;
import dev.drizzql.repository.RepositoryRelation;

public final class Repositories {
    private Repositories() {
    }

    public static final class ProjectRepository
            extends DrizzqlRepository<ProjectGraph.Project> {
        public ProjectRepository(Drizzql db) {
            super(db, Schema.Projects.TABLE);
        }
    }

    public static final class UserRepository
            extends DrizzqlRepository<ProjectGraph.User> {
        public UserRepository(Drizzql db) {
            super(db, Schema.Users.TABLE);
        }
    }

    public static final class TaskRepository
            extends DrizzqlRepository<ProjectGraph.Task> {
        public TaskRepository(Drizzql db) {
            super(db, Schema.Tasks.TABLE);
        }
    }

    public static final class ProjectMemberRepository
            extends DrizzqlRepository<ProjectGraph.Member> {
        public ProjectMemberRepository(Drizzql db) {
            super(db, Schema.ProjectMembers.TABLE);
        }
    }

    public static final class Relations {
        public static final RepositoryRelation<ProjectGraph.Task, ProjectGraph.User>
                ASSIGNEE = RepositoryRelation.of(
                        ProjectGraph.Task.class,
                        Schema.Tasks.ASSIGNEE,
                        ProjectGraph.User.class);

        public static final RepositoryRelation<
                ProjectGraph.Project,
                ProjectGraph.Task> TASKS =
                RepositoryRelation.of(
                                ProjectGraph.Project.class,
                                Schema.Projects.TASKS,
                                ProjectGraph.Task.class)
                        .orderBy(Schema.Tasks.ID.asc())
                        .with(ASSIGNEE);

        public static final RepositoryRelation<
                ProjectGraph.Project,
                ProjectGraph.User> MEMBERS =
                RepositoryRelation.of(
                        ProjectGraph.Project.class,
                        Schema.Projects.MEMBERS,
                        ProjectGraph.User.class);

        private Relations() {
        }
    }
}
