package dev.drizzql.tests;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertThrows;

import dev.drizzql.jdbc.Drizzql;
import dev.drizzql.jdbc.Records;
import dev.drizzql.query.Select;
import dev.drizzql.query.Projection;
import dev.drizzql.relation.RelatedRows;
import dev.drizzql.relation.Relation;
import dev.drizzql.relation.RelationLoader;
import dev.drizzql.relation.RelationEdge;
import dev.drizzql.relation.RelationQuery;
import dev.drizzql.relation.RelationResult;
import dev.drizzql.relation.RelationOptions;
import dev.drizzql.relation.Relationship;
import dev.drizzql.relation.RowKey;
import dev.drizzql.schema.Column;
import dev.drizzql.schema.ComparableColumn;
import dev.drizzql.schema.Key;
import dev.drizzql.schema.StringColumn;
import dev.drizzql.schema.Table;
import dev.drizzql.sql.Dialects;
import dev.drizzql.sql.Dialect;
import dev.drizzql.sql.DialectCapabilities;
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
    void withDslLoadsNestedGraphWithoutPerParentQueries() throws Exception {
        seedDefaultGraph();
        countedDataSource.reset();

        RelationQuery<ProjectRow> projects = new RelationLoader(db).query(
                Select.from(Projects.TABLE)
                        .select(projectColumns())
                        .where(Projects.TENANT_ID.eq("a"))
                        .orderBy(Projects.ID.asc()),
                ProjectRow.class);
        RelationEdge<ProjectRow, TaskRow> tasks = projects.with(
                PROJECT_TASKS,
                Select.from(Tasks.TABLE)
                        .select(taskColumns())
                        .orderBy(Tasks.ID.asc()),
                TaskRow.class);
        RelationEdge<TaskRow, UserRow> assignees = tasks.with(
                TASK_ASSIGNEE,
                Select.from(Users.TABLE)
                        .select(userColumns()),
                UserRow.class);
        RelationEdge<ProjectRow, UserRow> members = projects.with(
                PROJECT_MEMBERS,
                Select.from(Users.TABLE)
                        .select(userColumns()),
                UserRow.class);

        RelationResult<ProjectRow> result = projects.fetch();
        ProjectRow project = result.roots().getFirst();

        assertEquals(4, countedDataSource.executions());
        assertEquals(List.of("task-a", "unassigned"), result.related(tasks, project).stream()
                .map(TaskRow::title)
                .toList());
        assertEquals("Alice", result.one(assignees, result.related(tasks, project).getFirst())
                .orElseThrow()
                .name());
        assertEquals(List.of("Alice"), result.related(members, project).stream()
                .map(UserRow::name)
                .toList());
    }

    @Test
    void withDslKeepsOneBatchPerEdgeForFiftyRoots() throws Exception {
        seedUsersAndSharedAssignee();
        for (long id = 1; id <= 50; id++) {
            seedProject("scale", id, "project-" + id);
            seedTask("scale", id, id, "task-" + id, 1L);
        }
        countedDataSource.reset();

        RelationQuery<ProjectRow> projects = new RelationLoader(db).query(
                Select.from(Projects.TABLE)
                        .select(projectColumns())
                        .where(Projects.TENANT_ID.eq("scale"))
                        .orderBy(Projects.ID.asc())
                        .limit(50),
                ProjectRow.class);
        RelationEdge<ProjectRow, TaskRow> tasks = projects.with(
                PROJECT_TASKS,
                Select.from(Tasks.TABLE).select(taskColumns()),
                TaskRow.class);
        RelationEdge<TaskRow, UserRow> assignees = tasks.with(
                TASK_ASSIGNEE,
                Select.from(Users.TABLE).select(userColumns()),
                UserRow.class);

        RelationResult<ProjectRow> result = projects.fetch();

        assertEquals(3, countedDataSource.executions());
        assertEquals(50, result.roots().size());
        assertTrue(result.roots().stream()
                .flatMap(project -> result.related(tasks, project).stream())
                .allMatch(task -> result.one(assignees, task).orElseThrow().name().equals("Shared")));
    }

    @Test
    void schemaRelationsLoadNestedSiblingsAndKeepTenantsSeparate() throws Exception {
        seedDefaultGraph();
        seedProject("b", 1, "beta");
        seedTask("b", 10, 1, "task-b", null);
        seedUser("b", 1, "Bob");
        seedMember("b", 1, 1);
        countedDataSource.reset();

        RelationResult<ProjectRow> result = db.transaction(tx -> tx.query(
                        Select.from(Projects.TABLE).select(projectColumns())
                                .orderBy(Projects.TENANT_ID.asc(), Projects.ID.asc()), ProjectRow.class)
                .with(Projects.TASKS, tasks -> tasks.with(Tasks.ASSIGNEE))
                .with(Projects.MEMBERS)
                .fetch());

        assertEquals(4, countedDataSource.executions());
        ProjectRow a = result.roots().get(0);
        ProjectRow b = result.roots().get(1);
        assertEquals(List.of("task-a", "unassigned"), result.related(Projects.TASKS, a).stream()
                .map(TaskRow::title).toList());
        assertEquals(List.of("task-b"), result.related(Projects.TASKS, b).stream()
                .map(TaskRow::title).toList());
        assertEquals("Alice", result.one(Tasks.ASSIGNEE, result.related(Projects.TASKS, a).getFirst())
                .orElseThrow().name());
        assertEquals(Optional.empty(), result.one(Tasks.ASSIGNEE, result.related(Projects.TASKS, b).getFirst()));
        assertEquals(List.of("Bob"), result.related(Projects.MEMBERS, b).stream().map(UserRow::name).toList());
    }

    @Test
    void schemaRelationsKeepBatchBudgetForFiftyRootsAndEmptyPages() throws Exception {
        seedUsersAndSharedAssignee();
        for (long id = 1; id <= 50; id++) {
            seedProject("scale", id, "project-" + id);
            seedTask("scale", id, id, "task-" + id, 1L);
        }
        countedDataSource.reset();
        RelationResult<ProjectRow> result = db.query(Projects.TABLE, ProjectRow.class)
                .with(Projects.TASKS, tasks -> tasks.with(Tasks.ASSIGNEE))
                .fetch();
        assertEquals(3, countedDataSource.executions());
        assertEquals(50, result.roots().size());
        assertTrue(result.roots().stream().allMatch(project -> {
            List<TaskRow> tasks = result.related(Projects.TASKS, project);
            return tasks.size() == 1 && result.one(Tasks.ASSIGNEE, tasks.getFirst())
                    .orElseThrow().name().equals("Shared");
        }));

        countedDataSource.reset();
        RelationResult<ProjectRow> empty = db.query(
                        Select.from(Projects.TABLE).select(projectColumns()).where(Projects.ID.eq(999L)),
                        ProjectRow.class)
                .with(Projects.TASKS, tasks -> tasks.with(Tasks.ASSIGNEE))
                .fetch();
        assertEquals(List.of(), empty.roots());
        assertEquals(1, countedDataSource.executions());
    }

    @Test
    void descriptorQueriesRejectWrongSourcesAndAmbiguousRepeatedRelations() throws Exception {
        seedDefaultGraph();
        Relation<ProjectRow, UserRow> wrongSource = Relation.of(
                () -> Relationship.manyToOne(Tasks.ASSIGNEE_KEY, Users.KEY), UserRow.class);
        assertThrows(IllegalArgumentException.class,
                () -> db.query(Projects.TABLE, ProjectRow.class).with(wrongSource));
        RelationResult<ProjectRow> result = db.query(Projects.TABLE, ProjectRow.class)
                .with(Projects.TASKS).with(Projects.TASKS).fetch();
        assertThrows(IllegalArgumentException.class, () -> result.related(Projects.TASKS, result.roots().getFirst()));
        assertThrows(IllegalArgumentException.class, () -> result.related(Projects.MEMBERS, result.roots().getFirst()));
    }

    @Test
    void schemaRelationSplitsCompositeKeysAndReservesFilterBinds() throws Exception {
        for (long id = 1; id <= 11; id++) {
            seedProject("batch", id, "project-" + id);
            seedTask("batch", id, id, "task-" + id, null);
        }
        Dialect limited = new Dialect() {
            public String id() { return Dialects.SQLITE.id(); }
            public String displayName() { return Dialects.SQLITE.displayName(); }
            public DialectCapabilities capabilities() {
                DialectCapabilities c = Dialects.SQLITE.capabilities();
                return new DialectCapabilities(c.identifierQuote(), c.paginationStyle(), c.supportsReturnedRows(),
                        c.returnedColumnLimit(), c.supportsGeneratedKeys(), 21);
            }
        };
        Relation<ProjectRow, TaskRow> filteredTasks = Relation.of(
                () -> Relationship.oneToMany(Projects.KEY, Tasks.PROJECT_KEY),
                () -> Select.from(Tasks.TABLE).select(taskColumns())
                        .where(Tasks.TITLE.notEq("filtered")),
                TaskRow.class);
        countedDataSource.reset();
        RelationResult<ProjectRow> result = new Drizzql(countedDataSource, limited)
                .query(Projects.TABLE, ProjectRow.class).with(filteredTasks).fetch();
        assertEquals(3, countedDataSource.executions());
        assertEquals(11, result.roots().size());
        assertTrue(result.roots().stream().allMatch(project -> result.related(filteredTasks, project).size() == 1));
    }

    @Test
    void derivedProjectionsRejectMissingOrAmbiguousColumns() {
        assertThrows(IllegalArgumentException.class, () -> db.query(Projects.TABLE, MissingColumn.class));
        assertThrows(IllegalArgumentException.class, () -> db.query(Projects.TABLE, AmbiguousColumns.class));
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

    record MissingColumn(long missing) {
    }

    record AmbiguousColumns(String tenantId, String tenant_id) {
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
        static final Relation<ProjectRow, TaskRow> TASKS = Relation.of(
                () -> Relationship.oneToMany(KEY, Tasks.PROJECT_KEY),
                () -> Select.from(Tasks.TABLE).select(taskColumns()).orderBy(Tasks.ID.asc()),
                TaskRow.class);
        static final Relation<ProjectRow, UserRow> MEMBERS = Relation.of(
                () -> Relationship.manyToMany(KEY, ProjectMembers.PROJECT_KEY, ProjectMembers.USER_KEY, Users.KEY),
                UserRow.class);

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
        static final Relation<TaskRow, UserRow> ASSIGNEE = Relation.of(
                () -> Relationship.manyToOne(ASSIGNEE_KEY, Users.KEY), UserRow.class);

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
