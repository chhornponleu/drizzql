package dev.drizzql.demo.spring;

import dev.drizzql.repository.RepositoryRelation;

public final class TodoRelations {
    public static final RepositoryRelation<TodoRow, TodoNote> NOTES =
            RepositoryRelation.of(TodoRow.class, Schema.Todos.NOTES, TodoNote.class)
                    .select(
                            Schema.TodoNotes.ID,
                            Schema.TodoNotes.TODO_ID,
                            Schema.TodoNotes.BODY)
                    .orderBy(Schema.TodoNotes.ID.asc());

    private TodoRelations() {
    }
}
