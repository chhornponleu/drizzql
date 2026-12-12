package dev.drizzql.demo.spring;

import dev.drizzql.schema.Column;
import dev.drizzql.schema.ComparableColumn;
import dev.drizzql.schema.Key;
import dev.drizzql.schema.StringColumn;
import dev.drizzql.schema.Table;
import dev.drizzql.relation.Relationship;

public final class Schema {
    private Schema() {
    }

    public static final class Projects extends Table {
        public static final Projects TABLE = new Projects();
        public static final StringColumn TENANT_ID = TABLE.tenantId;
        public static final ComparableColumn<Long> ID = TABLE.id;
        public static final StringColumn NAME = TABLE.name;
        public static final Key KEY = TABLE.key;
        public static final Relationship TASKS =
                Relationship.oneToMany(KEY, Tasks.PROJECT_KEY);
        public static final Relationship MEMBERS =
                Relationship.manyToMany(
                        KEY, ProjectMembers.PROJECT_KEY, ProjectMembers.USER_KEY, Users.KEY);

        private final StringColumn tenantId;
        private final ComparableColumn<Long> id;
        private final StringColumn name;
        private final Key key;

        private Projects() {
            super("projects");
            tenantId = varcharColumn("tenant_id", false);
            id = bigintColumn("id", false);
            name = varcharColumn("name", false);
            key = primaryKey(tenantId, id);
        }
    }

    public static final class Users extends Table {
        public static final Users TABLE = new Users();
        public static final StringColumn TENANT_ID = TABLE.tenantId;
        public static final ComparableColumn<Long> ID = TABLE.id;
        public static final StringColumn NAME = TABLE.name;
        public static final Key KEY = TABLE.key;

        private final StringColumn tenantId;
        private final ComparableColumn<Long> id;
        private final StringColumn name;
        private final Key key;

        private Users() {
            super("users");
            tenantId = varcharColumn("tenant_id", false);
            id = bigintColumn("id", false);
            name = varcharColumn("name", false);
            key = primaryKey(tenantId, id);
        }
    }

    public static final class Tasks extends Table {
        public static final Tasks TABLE = new Tasks();
        public static final StringColumn TENANT_ID = TABLE.tenantId;
        public static final ComparableColumn<Long> ID = TABLE.id;
        public static final ComparableColumn<Long> PROJECT_ID = TABLE.projectId;
        public static final ComparableColumn<Long> ASSIGNEE_ID = TABLE.assigneeId;
        public static final StringColumn TITLE = TABLE.title;
        public static final Key KEY = TABLE.key;
        public static final Key PROJECT_KEY = Key.of(TENANT_ID, PROJECT_ID);
        public static final Key ASSIGNEE_KEY = Key.of(TENANT_ID, ASSIGNEE_ID);
        public static final Relationship ASSIGNEE =
                Relationship.manyToOne(ASSIGNEE_KEY, Users.KEY);

        private final StringColumn tenantId;
        private final ComparableColumn<Long> id;
        private final ComparableColumn<Long> projectId;
        private final ComparableColumn<Long> assigneeId;
        private final StringColumn title;
        private final Key key;

        private Tasks() {
            super("tasks");
            tenantId = varcharColumn("tenant_id", false);
            id = generatedBigintColumn("id");
            projectId = bigintColumn("project_id", false);
            assigneeId = bigintColumn("assignee_id", true);
            title = varcharColumn("title", false);
            key = primaryKey(tenantId, id);
        }
    }

    public static final class ProjectMembers extends Table {
        public static final ProjectMembers TABLE = new ProjectMembers();
        public static final StringColumn TENANT_ID = TABLE.tenantId;
        public static final ComparableColumn<Long> PROJECT_ID = TABLE.projectId;
        public static final ComparableColumn<Long> USER_ID = TABLE.userId;
        public static final Key PROJECT_KEY = Key.of(TENANT_ID, PROJECT_ID);
        public static final Key USER_KEY = Key.of(TENANT_ID, USER_ID);
        public static final Key KEY = TABLE.key;

        private final StringColumn tenantId;
        private final ComparableColumn<Long> projectId;
        private final ComparableColumn<Long> userId;
        private final Key key;

        private ProjectMembers() {
            super("project_members");
            tenantId = varcharColumn("tenant_id", false);
            projectId = bigintColumn("project_id", false);
            userId = bigintColumn("user_id", false);
            key = primaryKey(tenantId, projectId, userId);
        }
    }

    public static final class Todos extends Table {
        public static final Todos TABLE = new Todos();
        public static final ComparableColumn<Long> ID = TABLE.id;
        public static final StringColumn TITLE = TABLE.title;
        public static final Column<Boolean> COMPLETED = TABLE.completed;
        public static final Key KEY = TABLE.key;
        public static final Relationship NOTES =
                Relationship.oneToMany(KEY, TodoNotes.TODO_KEY);

        private final ComparableColumn<Long> id;
        private final StringColumn title;
        private final Column<Boolean> completed;
        private final Key key;

        private Todos() {
            super("todos");
            id = generatedBigintColumn("id");
            title = varcharColumn("title", false);
            completed = markDefaulted(booleanColumn("completed", false));
            key = primaryKey(id);
        }
    }

    public static final class TodoNotes extends Table {
        public static final TodoNotes TABLE = new TodoNotes();
        public static final ComparableColumn<Long> ID = TABLE.id;
        public static final ComparableColumn<Long> TODO_ID = TABLE.todoId;
        public static final StringColumn BODY = TABLE.body;
        public static final Key TODO_KEY = Key.of(TODO_ID);
        public static final Key KEY = TABLE.key;

        private final ComparableColumn<Long> id;
        private final ComparableColumn<Long> todoId;
        private final StringColumn body;
        private final Key key;

        private TodoNotes() {
            super("todo_notes");
            id = generatedBigintColumn("id");
            todoId = bigintColumn("todo_id", false);
            body = varcharColumn("body", false);
            key = primaryKey(id);
        }
    }
}
