package dev.drizzql.tests;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.drizzql.jdbc.Drizzql;
import dev.drizzql.jdbc.Records;
import dev.drizzql.query.Select;
import dev.drizzql.query.Projection;
import dev.drizzql.relation.RelatedRows;
import dev.drizzql.relation.RelationLoader;
import dev.drizzql.relation.RelationOptions;
import dev.drizzql.relation.Relationship;
import dev.drizzql.relation.RowKey;
import dev.drizzql.schema.Column;
import dev.drizzql.schema.ComparableColumn;
import dev.drizzql.schema.Key;
import dev.drizzql.schema.StringColumn;
import dev.drizzql.schema.Table;
import dev.drizzql.sql.Dialects;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.sqlite.SQLiteDataSource;

final class RelationBudgetTckTest {
    @TempDir
    Path temporaryDirectory;

    private SQLiteDataSource rawDataSource;
    private StatementCountingDataSource countedDataSource;
    private Drizzql db;

    @BeforeEach
    void setUp() throws Exception {
        rawDataSource = new SQLiteDataSource();
        rawDataSource.setUrl("jdbc:sqlite:" + temporaryDirectory.resolve("relations.sqlite"));
        rawDataSource.setEnforceForeignKeys(true);
        try (Connection connection = rawDataSource.getConnection();
             Statement statement = connection.createStatement()) {
            statement.execute("PRAGMA foreign_keys = ON");
            statement.execute("""
                    CREATE TABLE projects (
                      tenant_id TEXT NOT NULL,
                      id INTEGER NOT NULL,
                      name TEXT NOT NULL,
                      PRIMARY KEY (tenant_id, id)
                    )
                    """);
            statement.execute("""
                    CREATE TABLE users (
                      tenant_id TEXT NOT NULL,
                      id INTEGER NOT NULL,
                      name TEXT NOT NULL,
                      PRIMARY KEY (tenant_id, id)
                    )
                    """);
            statement.execute("""
                    CREATE TABLE tasks (
                      tenant_id TEXT NOT NULL,
                      id INTEGER NOT NULL,
                      project_id INTEGER NOT NULL,
                      assignee_id INTEGER,
                      title TEXT NOT NULL,
                      PRIMARY KEY (tenant_id, id),
                      FOREIGN KEY (tenant_id, project_id) REFERENCES projects (tenant_id, id),
                      FOREIGN KEY (tenant_id, assignee_id) REFERENCES users (tenant_id, id)
                    )
                    """);
            statement.execute("""
                    CREATE TABLE project_members (
                      tenant_id TEXT NOT NULL,
                      project_id INTEGER NOT NULL,
                      user_id INTEGER NOT NULL,
                      PRIMARY KEY (tenant_id, project_id, user_id),
                      FOREIGN KEY (tenant_id, project_id) REFERENCES projects (tenant_id, id),
                      FOREIGN KEY (tenant_id, user_id) REFERENCES users (tenant_id, id)
                    )
                    """);
            statement.execute("CREATE INDEX tasks_project_lookup ON tasks (tenant_id, project_id)");
            statement.execute("CREATE INDEX tasks_assignee_lookup ON tasks (tenant_id, assignee_id)");
            statement.execute("CREATE INDEX members_project_lookup ON project_members (tenant_id, project_id)");
        }
        countedDataSource = new StatementCountingDataSource(rawDataSource);
        db = new Drizzql(countedDataSource, Dialects.SQLITE);
    }

    @Test
    void emptyRootPageExecutesOnlyTheRootSelect() throws Exception {
        seedDefaultGraph();
        countedDataSource.reset();

        List<ProjectView> graph = db.transaction(tx -> loadGraph(
                Select.from(Projects.TABLE)
                        .select(projectColumns())
                        .where(Projects.ID.eq(999L)),
                RelationOptions.bindBudget(100),
                new RelationLoader(tx)));

        assertEquals(List.of(), graph);
        assertEquals(1, countedDataSource.executions());
    }

    @Test
    void loadsTasksAssigneesAndMembersWithFourStatements() throws Exception {
        seedDefaultGraph();
        countedDataSource.reset();

        List<ProjectView> graph = db.transaction(tx -> loadGraph(
                Select.from(Projects.TABLE)
                        .select(projectColumns())
                        .where(Projects.TENANT_ID.eq("a"))
                        .orderBy(Projects.ID.asc()),
                RelationOptions.defaults(),
                new RelationLoader(tx)));

        assertEquals(4, countedDataSource.executions());
        assertEquals(List.of("alpha"), graph.stream().map(ProjectView::name).toList());
        assertEquals(List.of("task-a", "unassigned"), graph.getFirst().tasks().stream()
                .map(TaskView::title)
                .toList());
        assertEquals(Optional.of("Alice"), graph.getFirst().tasks().getFirst().assignee().map(UserRow::name));
        assertEquals(Optional.empty(), graph.getFirst().tasks().get(1).assignee());
        assertEquals(List.of("Alice"), graph.getFirst().members().stream().map(UserRow::name).toList());
    }

    @Test
    void compositeKeysKeepOverlappingTenantIdsSeparate() throws Exception {
        seedDefaultGraph();
        seedProject("b", 1, "beta");
        seedTask("b", 10, 1, "task-b", null);
        seedUser("b", 1, "Bob");
        seedMember("b", 1, 1);
        countedDataSource.reset();

        List<ProjectView> graph = db.transaction(tx -> loadGraph(
                Select.from(Projects.TABLE)
                        .select(projectColumns())
                        .orderBy(Projects.TENANT_ID.asc(), Projects.ID.asc()),
                RelationOptions.defaults(),
                new RelationLoader(tx)));

        ProjectView tenantA = graph.stream()
                .filter(project -> project.tenantId().equals("a"))
                .findFirst()
                .orElseThrow();
        ProjectView tenantB = graph.stream()
                .filter(project -> project.tenantId().equals("b"))
                .findFirst()
                .orElseThrow();
        assertEquals(List.of("task-a", "unassigned"), tenantA.tasks().stream().map(TaskView::title).toList());
        assertEquals(List.of("task-b"), tenantB.tasks().stream().map(TaskView::title).toList());
        assertEquals(List.of("Bob"), tenantB.members().stream().map(UserRow::name).toList());
    }

    @Test
    void splitsElevenCompositeRootKeysUsingTenKeyBatches() throws Exception {
        for (long id = 1; id <= 11; id++) {
            seedProject("batch", id, "project-" + id);
            seedTask("batch", id, id, "task-" + id, null);
        }
        countedDataSource.reset();

        List<ProjectRow> roots = db.select(
                Select.from(Projects.TABLE)
                        .select(projectColumns())
                        .orderBy(Projects.ID.asc()),
                Records.mapper(ProjectRow.class));
        RelatedRows<ProjectRow, TaskRow> tasks = new RelationLoader(db).load(
                PROJECT_TASKS,
                roots,
                project -> RowKey.of(project.tenantId(), project.id()),
                Select.from(Tasks.TABLE)
                        .select(taskColumns())
                        .where(Tasks.TITLE.notEq("filtered"))
                        .orderBy(Tasks.ID.asc()),
                Records.mapper(TaskRow.class),
                RelationOptions.bindBudget(21));

        assertEquals(3, countedDataSource.executions());
        assertEquals(11, tasks.roots().size());
        assertTrue(tasks.roots().stream().allMatch(root -> tasks.children(root).size() == 1));
    }

    @Test
    void oneAndFiftyRootsDoNotCreatePerParentQueries() throws Exception {
        seedUsersAndSharedAssignee();
        for (long id = 1; id <= 50; id++) {
            seedProject("scale", id, "project-" + id);
            seedTask("scale", id, id, "task-" + id, 1L);
        }
        countedDataSource.reset();

        List<ProjectRow> oneRoot = db.select(
                Select.from(Projects.TABLE)
                        .select(projectColumns())
                        .where(Projects.ID.eq(1L))
                        .orderBy(Projects.ID.asc()),
                Records.mapper(ProjectRow.class));
        RelatedRows<ProjectRow, TaskRow> oneTasks = new RelationLoader(db).load(
                PROJECT_TASKS,
                oneRoot,
                project -> RowKey.of(project.tenantId(), project.id()),
                Select.from(Tasks.TABLE).select(taskColumns()),
                Records.mapper(TaskRow.class));
        List<TaskRow> oneTaskRows = oneTasks.roots().stream()
                .flatMap(root -> oneTasks.children(root).stream())
                .toList();
        new RelationLoader(db).load(
                TASK_ASSIGNEE,
                oneTaskRows,
                task -> RowKey.of(task.tenantId(), task.assigneeId()),
                Select.from(Users.TABLE).select(userColumns()),
                Records.mapper(UserRow.class));
        assertEquals(3, countedDataSource.executions());

        countedDataSource.reset();
        List<ProjectRow> fiftyRoots = db.select(
                Select.from(Projects.TABLE)
                        .select(projectColumns())
                        .where(Projects.TENANT_ID.eq("scale"))
                        .orderBy(Projects.ID.asc())
                        .limit(50),
                Records.mapper(ProjectRow.class));
        RelatedRows<ProjectRow, TaskRow> fiftyTasks = new RelationLoader(db).load(
                PROJECT_TASKS,
                fiftyRoots,
                project -> RowKey.of(project.tenantId(), project.id()),
                Select.from(Tasks.TABLE).select(taskColumns()),
                Records.mapper(TaskRow.class));
        List<TaskRow> fiftyTaskRows = fiftyTasks.roots().stream()
                .flatMap(root -> fiftyTasks.children(root).stream())
                .toList();
        RelatedRows<TaskRow, UserRow> fiftyAssignees = new RelationLoader(db).load(
                TASK_ASSIGNEE,
                fiftyTaskRows,
                task -> RowKey.of(task.tenantId(), task.assigneeId()),
                Select.from(Users.TABLE).select(userColumns()),
                Records.mapper(UserRow.class));
        assertEquals(50, fiftyTaskRows.size());
        assertEquals(50, fiftyAssignees.roots().size());
        assertTrue(fiftyAssignees.roots().stream()
                .allMatch(task -> fiftyAssignees.one(task).map(UserRow::name).orElseThrow().equals("Shared")));
        assertEquals(3, countedDataSource.executions());
    }

    private static List<ProjectView> loadGraph(
            Select projectQuery,
            RelationOptions options,
            RelationLoader loader) {
        List<ProjectRow> projects = loader.loadRoots(projectQuery, Records.mapper(ProjectRow.class));
        RelatedRows<ProjectRow, TaskRow> tasks = loader.load(
                PROJECT_TASKS,
                projects,
                project -> RowKey.of(project.tenantId(), project.id()),
                Select.from(Tasks.TABLE).select(taskColumns()).orderBy(Tasks.ID.asc()),
                Records.mapper(TaskRow.class),
                options);
        List<TaskRow> allTasks = tasks.roots().stream()
                .flatMap(project -> tasks.children(project).stream())
                .toList();
        RelatedRows<TaskRow, UserRow> assignees = loader.load(
                TASK_ASSIGNEE,
                allTasks,
                task -> RowKey.of(task.tenantId(), task.assigneeId()),
                Select.from(Users.TABLE).select(userColumns()).orderBy(Users.ID.asc()),
                Records.mapper(UserRow.class),
                options);
        RelatedRows<ProjectRow, UserRow> members = loader.load(
                PROJECT_MEMBERS,
                projects,
                project -> RowKey.of(project.tenantId(), project.id()),
                Select.from(Users.TABLE).select(userColumns()).orderBy(Users.ID.asc()),
                Records.mapper(UserRow.class),
                options);
        return tasks.assemble((project, projectTasks) -> new ProjectView(
                project.tenantId(),
                project.id(),
                project.name(),
                projectTasks.stream()
                        .map(task -> new TaskView(
                                task.id(),
                                task.title(),
                                assignees.one(task)))
                        .toList(),
                members.children(project)));
    }

    private static Projection<?>[] projectColumns() {
        return new Projection<?>[]{
                Projects.TENANT_ID.as("tenantId"),
                Projection.of(Projects.ID),
                Projection.of(Projects.NAME)
        };
    }

    private static Projection<?>[] taskColumns() {
        return new Projection<?>[]{
                Tasks.TENANT_ID.as("tenantId"),
                Projection.of(Tasks.ID),
                Tasks.PROJECT_ID.as("projectId"),
                Tasks.ASSIGNEE_ID.as("assigneeId"),
                Projection.of(Tasks.TITLE)
        };
    }

    private static Projection<?>[] userColumns() {
        return new Projection<?>[]{
                Users.TENANT_ID.as("tenantId"),
                Projection.of(Users.ID),
                Projection.of(Users.NAME)
        };
    }

    private void seedDefaultGraph() throws SQLException {
        seedProject("a", 1, "alpha");
        seedUser("a", 1, "Alice");
        seedTask("a", 1, 1, "task-a", 1L);
        seedTask("a", 2, 1, "unassigned", null);
        seedMember("a", 1, 1);
    }

    private void seedUsersAndSharedAssignee() throws SQLException {
        seedUser("scale", 1, "Shared");
    }

    private void seedProject(String tenant, long id, String name) throws SQLException {
        execute("INSERT INTO projects(tenant_id, id, name) VALUES (?, ?, ?)", tenant, id, name);
    }

    private void seedUser(String tenant, long id, String name) throws SQLException {
        execute("INSERT INTO users(tenant_id, id, name) VALUES (?, ?, ?)", tenant, id, name);
    }

    private void seedTask(String tenant, long id, long projectId, String title, Long assigneeId)
            throws SQLException {
        execute("INSERT INTO tasks(tenant_id, id, project_id, assignee_id, title) VALUES (?, ?, ?, ?, ?)",
                tenant, id, projectId, assigneeId, title);
    }

    private void seedMember(String tenant, long projectId, long userId) throws SQLException {
        execute("INSERT INTO project_members(tenant_id, project_id, user_id) VALUES (?, ?, ?)",
                tenant, projectId, userId);
    }

    private void execute(String sql, Object... values) throws SQLException {
        try (Connection connection = rawDataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            for (int index = 0; index < values.length; index++) {
                statement.setObject(index + 1, values[index]);
            }
            statement.executeUpdate();
        }
    }

    record ProjectRow(String tenantId, long id, String name) {
    }

    record TaskRow(String tenantId, long id, long projectId, Long assigneeId, String title) {
    }

    record UserRow(String tenantId, long id, String name) {
    }

    record ProjectView(
            String tenantId,
            long id,
            String name,
            List<TaskView> tasks,
            List<UserRow> members) {
    }

    record TaskView(long id, String title, Optional<UserRow> assignee) {
    }

    static final class Projects extends Table {
        static final Projects TABLE = new Projects();
        static final StringColumn TENANT_ID = TABLE.tenantId;
        static final ComparableColumn<Long> ID = TABLE.id;
        static final StringColumn NAME = TABLE.name;
        static final Key KEY = Key.of(TENANT_ID, ID);

        private final StringColumn tenantId;
        private final ComparableColumn<Long> id;
        private final StringColumn name;

        Projects() {
            super("projects");
            tenantId = varcharColumn("tenant_id", false);
            id = bigintColumn("id", false);
            name = varcharColumn("name", false);
        }
    }

    static final class Users extends Table {
        static final Users TABLE = new Users();
        static final StringColumn TENANT_ID = TABLE.tenantId;
        static final ComparableColumn<Long> ID = TABLE.id;
        static final StringColumn NAME = TABLE.name;
        static final Key KEY = Key.of(TENANT_ID, ID);

        private final StringColumn tenantId;
        private final ComparableColumn<Long> id;
        private final StringColumn name;

        Users() {
            super("users");
            tenantId = varcharColumn("tenant_id", false);
            id = bigintColumn("id", false);
            name = varcharColumn("name", false);
        }
    }

    static final class Tasks extends Table {
        static final Tasks TABLE = new Tasks();
        static final StringColumn TENANT_ID = TABLE.tenantId;
        static final ComparableColumn<Long> ID = TABLE.id;
        static final ComparableColumn<Long> PROJECT_ID = TABLE.projectId;
        static final ComparableColumn<Long> ASSIGNEE_ID = TABLE.assigneeId;
        static final StringColumn TITLE = TABLE.title;
        static final Key PROJECT_KEY = Key.of(TENANT_ID, PROJECT_ID);
        static final Key ASSIGNEE_KEY = Key.of(TENANT_ID, ASSIGNEE_ID);

        private final StringColumn tenantId;
        private final ComparableColumn<Long> id;
        private final ComparableColumn<Long> projectId;
        private final ComparableColumn<Long> assigneeId;
        private final StringColumn title;

        Tasks() {
            super("tasks");
            tenantId = varcharColumn("tenant_id", false);
            id = bigintColumn("id", false);
            projectId = bigintColumn("project_id", false);
            assigneeId = bigintColumn("assignee_id", true);
            title = varcharColumn("title", false);
        }
    }

    static final class ProjectMembers extends Table {
        static final ProjectMembers TABLE = new ProjectMembers();
        static final StringColumn TENANT_ID = TABLE.tenantId;
        static final ComparableColumn<Long> PROJECT_ID = TABLE.projectId;
        static final ComparableColumn<Long> USER_ID = TABLE.userId;
        static final Key PROJECT_KEY = Key.of(TENANT_ID, PROJECT_ID);
        static final Key USER_KEY = Key.of(TENANT_ID, USER_ID);

        private final StringColumn tenantId;
        private final ComparableColumn<Long> projectId;
        private final ComparableColumn<Long> userId;

        ProjectMembers() {
            super("project_members");
            tenantId = varcharColumn("tenant_id", false);
            projectId = bigintColumn("project_id", false);
            userId = bigintColumn("user_id", false);
        }
    }

    static final Relationship PROJECT_TASKS =
            Relationship.oneToMany(Projects.KEY, Tasks.PROJECT_KEY);
    static final Relationship TASK_ASSIGNEE =
            Relationship.manyToOne(Tasks.ASSIGNEE_KEY, Users.KEY);
    static final Relationship PROJECT_MEMBERS =
            Relationship.manyToMany(
                    Projects.KEY,
                    ProjectMembers.PROJECT_KEY,
                    ProjectMembers.USER_KEY,
                    Users.KEY);
}
