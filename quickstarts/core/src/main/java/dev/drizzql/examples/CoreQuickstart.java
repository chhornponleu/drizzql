package dev.drizzql.examples;

import dev.drizzql.jdbc.Drizzql;
import dev.drizzql.query.RenderedQuery;
import dev.drizzql.query.Select;
import dev.drizzql.repository.DrizzqlRepository;
import dev.drizzql.schema.ComparableColumn;
import dev.drizzql.schema.Key;
import dev.drizzql.schema.StringColumn;
import dev.drizzql.schema.Table;
import dev.drizzql.sql.Dialects;

public final class CoreQuickstart {
    private CoreQuickstart() {
    }

    public static void main(String[] args) {
        RenderedQuery query = Select.from(Tasks.TASKS)
                .select(Tasks.ID, Tasks.TITLE)
                .where(Tasks.TITLE.like("release%"))
                .orderBy(Tasks.ID.asc())
                .limit(10)
                .render(Dialects.SQLITE);
        System.out.println(query.sql());
    }

    static final class Tasks extends Table {
        static final Tasks TASKS = new Tasks();
        static final ComparableColumn<Long> ID = TASKS.id;
        static final StringColumn TITLE = TASKS.title;
        static final Key PRIMARY_KEY = TASKS.key;
        private final ComparableColumn<Long> id;
        private final StringColumn title;
        private final Key key;

        Tasks() {
            super("tasks");
            id = generatedBigintColumn("id");
            title = varcharColumn("title", false);
            key = primaryKey(id);
        }
    }

    record Task(long id, String title) {
    }

    static final class TaskRepository extends DrizzqlRepository<Task> {
        TaskRepository(Drizzql db) {
            super(db, Tasks.TASKS);
        }
    }
}
