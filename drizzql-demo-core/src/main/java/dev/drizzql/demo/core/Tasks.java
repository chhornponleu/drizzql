package dev.drizzql.demo.core;

import dev.drizzql.schema.Column;
import dev.drizzql.schema.ComparableColumn;
import dev.drizzql.schema.Key;
import dev.drizzql.schema.StringColumn;
import dev.drizzql.schema.Table;

public final class Tasks extends Table {
    public static final Tasks TASKS = new Tasks();
    public static final ComparableColumn<Long> ID = TASKS.id;
    public static final StringColumn TITLE = TASKS.title;
    public static final Column<TaskStatus> STATUS = TASKS.status;
    public static final Key PRIMARY_KEY = Key.of(ID);

    private final ComparableColumn<Long> id;
    private final StringColumn title;
    private final Column<TaskStatus> status;

    private Tasks() {
        super("tasks");
        id = bigintColumn("id", false);
        title = varcharColumn("title", false);
        status = enumColumn("status", TaskStatus.class, false);
    }
}
