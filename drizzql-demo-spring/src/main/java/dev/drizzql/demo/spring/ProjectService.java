package dev.drizzql.demo.spring;

import dev.drizzql.jdbc.Drizzql;
import dev.drizzql.jdbc.Records;
import dev.drizzql.query.Insert;
import dev.drizzql.query.Projection;
import dev.drizzql.query.Select;
import dev.drizzql.relation.RelatedRows;
import dev.drizzql.relation.RelationLoader;
import dev.drizzql.relation.Relationship;
import dev.drizzql.relation.RowKey;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public final class ProjectService {
    private static final Relationship PROJECT_TASKS =
            Relationship.oneToMany(Schema.Projects.KEY, Schema.Tasks.PROJECT_KEY);
    private static final Relationship TASK_ASSIGNEE =
            Relationship.manyToOne(Schema.Tasks.ASSIGNEE_KEY, Schema.Users.KEY);
    private static final Relationship PROJECT_MEMBERS =
            Relationship.manyToMany(
                    Schema.Projects.KEY,
                    Schema.ProjectMembers.PROJECT_KEY,
                    Schema.ProjectMembers.USER_KEY,
                    Schema.Users.KEY);

    private final Drizzql db;

    public ProjectService(Drizzql db) {
        this.db = db;
    }

    @Transactional(readOnly = true)
    public List<ProjectGraph.ProjectView> readProjects(String tenantId) {
        return db.transaction(tx -> {
            RelationLoader loader = new RelationLoader(tx);
            List<ProjectGraph.Project> projects = loader.loadRoots(
                    Select.from(Schema.Projects.TABLE)
                            .select(projectColumns())
                            .where(Schema.Projects.TENANT_ID.eq(tenantId))
                            .orderBy(Schema.Projects.ID.asc()),
                    Records.mapper(ProjectGraph.Project.class));
            RelatedRows<ProjectGraph.Project, ProjectGraph.Task> tasks = loader.load(
                    PROJECT_TASKS,
                    projects,
                    project -> RowKey.of(project.tenantId(), project.id()),
                    Select.from(Schema.Tasks.TABLE)
                            .select(taskColumns())
                            .orderBy(Schema.Tasks.ID.asc()),
                    Records.mapper(ProjectGraph.Task.class));
            List<ProjectGraph.Task> allTasks = tasks.roots().stream()
                    .flatMap(project -> tasks.children(project).stream())
                    .toList();
            RelatedRows<ProjectGraph.Task, ProjectGraph.User> assignees = loader.load(
                    TASK_ASSIGNEE,
                    allTasks,
                    task -> RowKey.of(task.tenantId(), task.assigneeId()),
                    Select.from(Schema.Users.TABLE)
                            .select(userColumns()),
                    Records.mapper(ProjectGraph.User.class));
            RelatedRows<ProjectGraph.Project, ProjectGraph.User> members = loader.load(
                    PROJECT_MEMBERS,
                    projects,
                    project -> RowKey.of(project.tenantId(), project.id()),
                    Select.from(Schema.Users.TABLE)
                            .select(userColumns()),
                    Records.mapper(ProjectGraph.User.class));
            return tasks.assemble((project, projectTasks) -> new ProjectGraph.ProjectView(
                    project.tenantId(),
                    project.id(),
                    project.name(),
                    projectTasks.stream()
                            .map(task -> new ProjectGraph.TaskView(
                                    task.id(),
                                    task.title(),
                                    assignees.one(task).orElse(null)))
                            .toList(),
                    members.children(project)));
        });
    }

    @Transactional
    public long createTask(String tenantId, ProjectGraph.CreateTask request) {
        return db.transaction(tx -> tx.insertGeneratedKey(
                Insert.into(Schema.Tasks.TABLE)
                        .set(Schema.Tasks.TENANT_ID, tenantId)
                        .set(Schema.Tasks.PROJECT_ID, request.projectId())
                        .set(Schema.Tasks.ASSIGNEE_ID, request.assigneeId())
                        .set(Schema.Tasks.TITLE, request.title())
                        .generatedKey(Schema.Tasks.ID),
                Schema.Tasks.ID));
    }

    private static Projection<?>[] projectColumns() {
        return new Projection<?>[]{
                Schema.Projects.TENANT_ID.as("tenantId"),
                Projection.of(Schema.Projects.ID),
                Projection.of(Schema.Projects.NAME)
        };
    }

    private static Projection<?>[] taskColumns() {
        return new Projection<?>[]{
                Schema.Tasks.TENANT_ID.as("tenantId"),
                Projection.of(Schema.Tasks.ID),
                Schema.Tasks.PROJECT_ID.as("projectId"),
                Schema.Tasks.ASSIGNEE_ID.as("assigneeId"),
                Projection.of(Schema.Tasks.TITLE)
        };
    }

    private static Projection<?>[] userColumns() {
        return new Projection<?>[]{
                Schema.Users.TENANT_ID.as("tenantId"),
                Projection.of(Schema.Users.ID),
                Projection.of(Schema.Users.NAME)
        };
    }
}
