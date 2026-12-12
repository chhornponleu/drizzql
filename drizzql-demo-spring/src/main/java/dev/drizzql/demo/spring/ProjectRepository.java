package dev.drizzql.demo.spring;

import dev.drizzql.jdbc.Drizzql;
import dev.drizzql.repository.DrizzqlRepository;
import org.springframework.stereotype.Repository;

@Repository
public class ProjectRepository extends DrizzqlRepository<ProjectGraph.Project> {
    public ProjectRepository(Drizzql db) {
        super(db, Schema.Projects.TABLE);
    }
}
