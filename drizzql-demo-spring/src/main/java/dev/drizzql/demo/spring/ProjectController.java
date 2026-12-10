package dev.drizzql.demo.spring;

import java.net.URI;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/tenants/{tenantId}")
public final class ProjectController {
    private final ProjectService projects;

    public ProjectController(ProjectService projects) {
        this.projects = projects;
    }

    @GetMapping("/projects")
    public List<ProjectGraph.ProjectView> projects(@PathVariable String tenantId) {
        return projects.readProjects(tenantId);
    }

    @PostMapping("/tasks")
    public ResponseEntity<Void> createTask(
            @PathVariable String tenantId,
            @RequestBody ProjectGraph.CreateTask task) {
        long id = projects.createTask(tenantId, task);
        return ResponseEntity.created(URI.create("/tenants/" + tenantId + "/tasks/" + id)).build();
    }
}
