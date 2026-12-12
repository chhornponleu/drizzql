package dev.drizzql.demo.spring;

import dev.drizzql.jdbc.Drizzql;
import dev.drizzql.repository.DrizzqlRepository;
import org.springframework.stereotype.Repository;

@Repository
public class TodoRepository extends DrizzqlRepository<TodoRow> {
    public TodoRepository(Drizzql db) {
        super(db, Schema.Todos.TABLE);
    }
}
