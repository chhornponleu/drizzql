package dev.drizzql.demo.spring;

import dev.drizzql.schema.Column;
import dev.drizzql.schema.ComparableColumn;
import dev.drizzql.schema.Key;
import dev.drizzql.schema.StringColumn;
import dev.drizzql.schema.Table;

public final class Schema {
    private Schema() {
    }

    public static final class Projects extends Table {
        public static final Projects TABLE = new Projects();
        public static final StringColumn TENANT_ID = TABLE.tenantId;
        public static final ComparableColumn<Long> ID = TABLE.id;
        public static final StringColumn NAME = TABLE.name;
        public static final Key KEY = Key.of(TENANT_ID, ID);

        private final StringColumn tenantId;
        private final ComparableColumn<Long> id;
        private final StringColumn name;

        private Projects() {
            super("projects");
            tenantId = varcharColumn("tenant_id", false);
            id = bigintColumn("id", false);
            name = varcharColumn("name", false);
        }
    }

    public static final class Users extends Table {
        public static final Users TABLE = new Users();
        public static final StringColumn TENANT_ID = TABLE.tenantId;
        public static final ComparableColumn<Long> ID = TABLE.id;
        public static final StringColumn NAME = TABLE.name;
        public static final Key KEY = Key.of(TENANT_ID, ID);

        private final StringColumn tenantId;
        private final ComparableColumn<Long> id;
        private final StringColumn name;

        private Users() {
            super("users");
            tenantId = varcharColumn("tenant_id", false);
            id = bigintColumn("id", false);
            name = varcharColumn("name", false);
        }
    }

    public static final class Tasks extends Table {
        public static final Tasks TABLE = new Tasks();
        public static final StringColumn TENANT_ID = TABLE.tenantId;
        public static final ComparableColumn<Long> ID = TABLE.id;
        public static final ComparableColumn<Long> PROJECT_ID = TABLE.projectId;
        public static final ComparableColumn<Long> ASSIGNEE_ID = TABLE.assigneeId;
        public static final StringColumn TITLE = TABLE.title;
        public static final Key KEY = Key.of(TENANT_ID, ID);
        public static final Key PROJECT_KEY = Key.of(TENANT_ID, PROJECT_ID);
        public static final Key ASSIGNEE_KEY = Key.of(TENANT_ID, ASSIGNEE_ID);

        private final StringColumn tenantId;
        private final ComparableColumn<Long> id;
        private final ComparableColumn<Long> projectId;
        private final ComparableColumn<Long> assigneeId;
        private final StringColumn title;

        private Tasks() {
            super("tasks");
            tenantId = varcharColumn("tenant_id", false);
            id = bigintColumn("id", false);
            projectId = bigintColumn("project_id", false);
            assigneeId = bigintColumn("assignee_id", true);
            title = varcharColumn("title", false);
        }
    }

    public static final class ProjectMembers extends Table {
        public static final ProjectMembers TABLE = new ProjectMembers();
        public static final StringColumn TENANT_ID = TABLE.tenantId;
        public static final ComparableColumn<Long> PROJECT_ID = TABLE.projectId;
        public static final ComparableColumn<Long> USER_ID = TABLE.userId;
        public static final Key PROJECT_KEY = Key.of(TENANT_ID, PROJECT_ID);
        public static final Key USER_KEY = Key.of(TENANT_ID, USER_ID);

        private final StringColumn tenantId;
        private final ComparableColumn<Long> projectId;
        private final ComparableColumn<Long> userId;

        private ProjectMembers() {
            super("project_members");
            tenantId = varcharColumn("tenant_id", false);
            projectId = bigintColumn("project_id", false);
            userId = bigintColumn("user_id", false);
        }
    }

    public static final class Todos extends Table {
        public static final Todos TABLE = new Todos();
        public static final ComparableColumn<Long> ID = TABLE.id;
        public static final StringColumn TITLE = TABLE.title;
        public static final Column<Boolean> COMPLETED = TABLE.completed;

        private final ComparableColumn<Long> id;
        private final StringColumn title;
        private final Column<Boolean> completed;

        private Todos() {
            super("todos");
            id = bigintColumn("id", false);
            title = varcharColumn("title", false);
            completed = booleanColumn("completed", false);
        }
    }
}
