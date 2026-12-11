package dev.drizzql.demo.spring;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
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
@Tag(name = "Projects", description = "Tenant-scoped project and task operations")
public final class ProjectController {
    private final ProjectService projects;

    public ProjectController(ProjectService projects) {
        this.projects = projects;
    }

    @GetMapping("/projects")
    @Operation(
            summary = "Read a tenant's project graph",
            description = "Returns a tenant-scoped page of projects with tasks, assignees, and members.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Nested project graph")
    })
    public List<ProjectGraph.ProjectView> projects(
            @Parameter(description = "Tenant identifier", example = "alpha")
            @PathVariable String tenantId) {
        return projects.readProjects(tenantId);
    }

    @PostMapping("/tasks")
    @Operation(
            summary = "Create a task",
            description = "Creates a task through a Spring-managed Drizzql transaction.")
    @ApiResponses({
            @ApiResponse(
                    responseCode = "201",
                    description = "Task created; Location identifies the tenant-scoped task"),
            @ApiResponse(responseCode = "400", description = "Invalid task request", content = @Content),
            @ApiResponse(responseCode = "500", description = "Database failure", content = @Content)
    })
    public ResponseEntity<Void> createTask(
            @Parameter(description = "Tenant identifier", example = "alpha")
            @PathVariable String tenantId,
            @io.swagger.v3.oas.annotations.parameters.RequestBody(
                    required = true,
                    content = @Content(schema = @Schema(implementation = ProjectGraph.CreateTask.class)))
            @RequestBody ProjectGraph.CreateTask task) {
        long id = projects.createTask(tenantId, task);
        return ResponseEntity.created(URI.create("/tenants/" + tenantId + "/tasks/" + id)).build();
    }
}
