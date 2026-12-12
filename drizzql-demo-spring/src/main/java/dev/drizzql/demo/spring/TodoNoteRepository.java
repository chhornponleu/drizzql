package dev.drizzql.demo.spring;

import dev.drizzql.jdbc.Drizzql;
import dev.drizzql.repository.DrizzqlRepository;
import org.springframework.stereotype.Repository;

@Repository
public class TodoNoteRepository extends DrizzqlRepository<TodoNote> {
    public TodoNoteRepository(Drizzql db) {
        super(db, Schema.TodoNotes.TABLE);
    }
}
