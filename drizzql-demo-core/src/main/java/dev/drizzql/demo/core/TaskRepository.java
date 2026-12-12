package dev.drizzql.demo.core;

import dev.drizzql.jdbc.Drizzql;
import dev.drizzql.repository.DrizzqlRepository;
import java.util.Optional;

public final class TaskRepository extends DrizzqlRepository<Task> {
    public TaskRepository(Drizzql db) {
        super(db, Tasks.TASKS);
    }

    public Task create(String title) {
        if (title == null || title.isBlank()) {
            throw new IllegalArgumentException("title must not be blank");
        }
        return insert(new Task(0, title, TaskStatus.OPEN)).returning();
    }

    public Optional<Task> read(long id) {
        return findByKey(id);
    }
}
