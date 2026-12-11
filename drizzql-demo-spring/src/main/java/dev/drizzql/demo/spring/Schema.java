package dev.drizzql.demo.spring;

import dev.drizzql.schema.Column;
import dev.drizzql.schema.ComparableColumn;
import dev.drizzql.schema.Key;
import dev.drizzql.schema.StringColumn;
import dev.drizzql.schema.Table;
import dev.drizzql.query.Projection;
import dev.drizzql.query.Select;
import dev.drizzql.relation.Relation;
import dev.drizzql.relation.Relationship;

public final class Schema {
    private Schema() {
    }

    public static final class Projects extends Table {
        public static final Projects TABLE = new Projects();
        public static final StringColumn TENANT_ID = TABLE.tenantId;
        public static final ComparableColumn<Long> ID = TABLE.id;
        public static final StringColumn NAME = TABLE.name;
        public static final Key KEY = Key.of(TENANT_ID, ID);
        public static final Relation<ProjectGraph.Project, ProjectGraph.Task> TASKS = Relation.of(
                () -> Relationship.oneToMany(KEY, Tasks.PROJECT_KEY),
                () -> Select.from(Tasks.TABLE)
                        .select(Tasks.TENANT_ID.as("tenantId"), Projection.of(Tasks.ID),
                                Tasks.PROJECT_ID.as("projectId"), Tasks.ASSIGNEE_ID.as("assigneeId"),
                                Projection.of(Tasks.TITLE))
                        .orderBy(Tasks.ID.asc()),
                ProjectGraph.Task.class);
        public static final Relation<ProjectGraph.Project, ProjectGraph.User> MEMBERS = Relation.of(
                () -> Relationship.manyToMany(KEY, ProjectMembers.PROJECT_KEY, ProjectMembers.USER_KEY, Users.KEY),
                ProjectGraph.User.class);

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
        public static final Relation<ProjectGraph.Task, ProjectGraph.User> ASSIGNEE = Relation.of(
                () -> Relationship.manyToOne(ASSIGNEE_KEY, Users.KEY),
                ProjectGraph.User.class);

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
        public static final Key KEY = Key.of(ID);
        public static final Relation<TodoRow, TodoNote> NOTES = Relation.of(
                () -> Relationship.oneToMany(KEY, TodoNotes.TODO_KEY),
                () -> Select.from(TodoNotes.TABLE)
                        .select(Projection.of(TodoNotes.ID), TodoNotes.TODO_ID.as("todoId"),
                                Projection.of(TodoNotes.BODY))
                        .orderBy(TodoNotes.ID.asc()),
                TodoNote.class);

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

    public static final class TodoNotes extends Table {
        public static final TodoNotes TABLE = new TodoNotes();
        public static final ComparableColumn<Long> ID = TABLE.id;
        public static final ComparableColumn<Long> TODO_ID = TABLE.todoId;
        public static final StringColumn BODY = TABLE.body;
        public static final Key TODO_KEY = Key.of(TODO_ID);

        private final ComparableColumn<Long> id;
        private final ComparableColumn<Long> todoId;
        private final StringColumn body;

        private TodoNotes() {
            super("todo_notes");
            id = bigintColumn("id", false);
            todoId = bigintColumn("todo_id", false);
            body = varcharColumn("body", false);
        }
    }
}
