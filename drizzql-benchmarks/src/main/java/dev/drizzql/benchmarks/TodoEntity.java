package dev.drizzql.benchmarks;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity(name = "BenchmarkTodo")
@Table(name = "todos")
public class TodoEntity {
    @Id
    @Column(name = "id")
    long id;

    @Column(name = "title", nullable = false)
    String title;

    @Column(name = "completed", nullable = false)
    boolean completed;

    protected TodoEntity() {
    }

    TodoEntity(long id) {
        this.id = id;
        this.title = "todo-" + id;
    }
}
