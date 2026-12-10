package dev.drizzql.demo.core;

import dev.drizzql.jdbc.Drizzql;
import dev.drizzql.jdbc.Records;
import dev.drizzql.query.Insert;
import dev.drizzql.query.Select;
import java.util.Optional;

public final class TaskRepository {
    private final Drizzql db;

    public TaskRepository(Drizzql db) {
        this.db = db;
    }

    public Task create(String title) {
        if (title == null || title.isBlank()) {
            throw new IllegalArgumentException("title must not be blank");
        }
        return db.transaction(tx -> {
            long id = tx.insertGeneratedKey(
                    Insert.into(Tasks.TASKS)
                            .set(Tasks.TITLE, title)
                            .set(Tasks.STATUS, TaskStatus.OPEN)
                            .generatedKey(Tasks.ID),
                    Tasks.ID);
            return tx.select(
                            Select.from(Tasks.TASKS)
                                    .select(Tasks.ID, Tasks.TITLE, Tasks.STATUS)
                                    .where(Tasks.ID.eq(id)),
                            Records.mapper(Task.class))
                    .getFirst();
        });
    }

    public Optional<Task> read(long id) {
        return db.select(
                        Select.from(Tasks.TASKS)
                                .select(Tasks.ID, Tasks.TITLE, Tasks.STATUS)
                                .where(Tasks.ID.eq(id)),
                        Records.mapper(Task.class))
                .stream()
                .findFirst();
    }
}
