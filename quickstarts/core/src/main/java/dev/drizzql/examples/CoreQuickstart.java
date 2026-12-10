package dev.drizzql.examples;

import dev.drizzql.query.RenderedQuery;
import dev.drizzql.query.Select;
import dev.drizzql.schema.ComparableColumn;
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
        private final ComparableColumn<Long> id;
        private final StringColumn title;

        Tasks() {
            super("tasks");
            id = bigintColumn("id", false);
            title = varcharColumn("title", false);
        }
    }
}
