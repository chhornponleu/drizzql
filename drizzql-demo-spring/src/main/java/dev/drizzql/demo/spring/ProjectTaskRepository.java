package dev.drizzql.demo.spring;

import dev.drizzql.jdbc.Drizzql;
import dev.drizzql.repository.DrizzqlRepository;
import org.springframework.stereotype.Repository;

@Repository
public class ProjectTaskRepository extends DrizzqlRepository<ProjectGraph.Task> {
    public ProjectTaskRepository(Drizzql db) {
        super(db, Schema.Tasks.TABLE);
    }
}
