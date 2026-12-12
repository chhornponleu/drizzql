package dev.drizzql.demo.spring;

import dev.drizzql.relation.RelationResult;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ProjectService {
    private final ProjectRepository projects;
    private final ProjectTaskRepository tasks;

    public ProjectService(ProjectRepository projects, ProjectTaskRepository tasks) {
        this.projects = projects;
        this.tasks = tasks;
    }

    @Transactional(readOnly = true)
    public List<ProjectGraph.ProjectView> readProjects(String tenantId) {
        RelationResult<ProjectGraph.Project> result = projects.select()
                .where(Schema.Projects.TENANT_ID.eq(tenantId))
                .orderBy(Schema.Projects.ID.asc())
                .with(ProjectRelations.TASKS)
                .with(ProjectRelations.MEMBERS)
                .fetch();
        return result.roots().stream()
                .map(project -> new ProjectGraph.ProjectView(
                        project.tenantId(),
                        project.id(),
                        project.name(),
                        result.related(ProjectRelations.TASKS, project).stream()
                                .map(task -> new ProjectGraph.TaskView(
                                task.id(),
                                task.title(),
                                result.one(ProjectRelations.ASSIGNEE, task).orElse(null)))
                                .toList(),
                        result.related(ProjectRelations.MEMBERS, project)))
                .toList();
    }

    @Transactional
    public long createTask(String tenantId, ProjectGraph.CreateTask request) {
        return tasks.insert(new ProjectGraph.Task(
                        tenantId,
                        0,
                        request.projectId(),
                        request.assigneeId(),
                        request.title()))
                .generatedKey();
    }
}
