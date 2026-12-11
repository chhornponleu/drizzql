package dev.drizzql.demo.spring;

import dev.drizzql.jdbc.Drizzql;
import dev.drizzql.query.Insert;
import dev.drizzql.query.Projection;
import dev.drizzql.query.Select;
import dev.drizzql.relation.RelationResult;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ProjectService {
    private final Drizzql db;

    public ProjectService(Drizzql db) {
        this.db = db;
    }

    @Transactional(readOnly = true)
    public List<ProjectGraph.ProjectView> readProjects(String tenantId) {
        return db.transaction(tx -> {
            RelationResult<ProjectGraph.Project> result = tx.query(
                    Select.from(Schema.Projects.TABLE)
                            .select(projectColumns())
                            .where(Schema.Projects.TENANT_ID.eq(tenantId))
                            .orderBy(Schema.Projects.ID.asc()),
                    ProjectGraph.Project.class)
                    .with(Schema.Projects.TASKS, tasks -> tasks.with(Schema.Tasks.ASSIGNEE))
                    .with(Schema.Projects.MEMBERS)
                    .fetch();
            return result.roots().stream()
                    .map(project -> new ProjectGraph.ProjectView(
                            project.tenantId(),
                            project.id(),
                            project.name(),
                            result.related(Schema.Projects.TASKS, project).stream()
                            .map(task -> new ProjectGraph.TaskView(
                                    task.id(),
                                    task.title(),
                                    result.one(Schema.Tasks.ASSIGNEE, task).orElse(null)))
                            .toList(),
                            result.related(Schema.Projects.MEMBERS, project)))
                    .toList();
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

}
