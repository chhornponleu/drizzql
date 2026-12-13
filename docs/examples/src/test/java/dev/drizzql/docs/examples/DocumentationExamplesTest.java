package dev.drizzql.docs.examples;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.drizzql.jdbc.Drizzql;
import dev.drizzql.query.ConflictUpdate;
import dev.drizzql.query.Insert;
import dev.drizzql.query.RenderedQuery;
import dev.drizzql.query.Select;
import dev.drizzql.relation.RelationResult;
import dev.drizzql.sql.Dialects;
import dev.drizzql.sql.UnsupportedDialectFeatureException;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.Statement;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.sqlite.SQLiteDataSource;

final class DocumentationExamplesTest {
    @TempDir
    Path directory;

    private Drizzql db;
    private Repositories.ProjectRepository projects;
    private Repositories.UserRepository users;
    private Repositories.TaskRepository tasks;
    private Repositories.ProjectMemberRepository members;

    @BeforeEach
    void setUp() throws Exception {
        SQLiteDataSource dataSource = new SQLiteDataSource();
        dataSource.setUrl("jdbc:sqlite:" + directory.resolve("docs.sqlite"));
        dataSource.setEnforceForeignKeys(true);
        try (Connection connection = dataSource.getConnection();
             Statement statement = connection.createStatement()) {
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
                      id INTEGER PRIMARY KEY AUTOINCREMENT,
                      project_id INTEGER NOT NULL,
                      assignee_id INTEGER,
                      title TEXT NOT NULL,
                      FOREIGN KEY (tenant_id, project_id)
                        REFERENCES projects (tenant_id, id),
                      FOREIGN KEY (tenant_id, assignee_id)
                        REFERENCES users (tenant_id, id)
                    )
                    """);
            statement.execute("""
                    CREATE TABLE project_members (
                      tenant_id TEXT NOT NULL,
                      project_id INTEGER NOT NULL,
                      user_id INTEGER NOT NULL,
                      PRIMARY KEY (tenant_id, project_id, user_id)
                    )
                    """);
        }
        db = new Drizzql(dataSource, Dialects.SQLITE);
        projects = new Repositories.ProjectRepository(db);
        users = new Repositories.UserRepository(db);
        tasks = new Repositories.TaskRepository(db);
        members = new Repositories.ProjectMemberRepository(db);
    }

    @Test
    void repositoryCrudAndGeneratedKeyExamplesCompileAndRun() {
        projects.insert(
                new ProjectGraph.Project("acme", 42, "Documentation"))
                .execute();
        ProjectGraph.Task created = tasks.insert(
                new ProjectGraph.Task(
                        "acme", 0, 42, null, "Write the guide"))
                .returning();

        assertTrue(created.id() > 0);
        assertEquals(
                created,
                tasks.findByKey("acme", created.id()).orElseThrow());

        assertEquals(1, tasks.update()
                .set(Schema.Tasks.TITLE, "Publish the guide")
                .where(Schema.Tasks.TENANT_ID.eq("acme"))
                .andWhere(Schema.Tasks.ID.eq(created.id()))
                .execute());
        assertEquals(1, tasks.delete()
                .where(
                        Schema.Tasks.TENANT_ID.eq("acme")
                                .and(Schema.Tasks.ID.eq(created.id())))
                .execute());
    }

    @Test
    void relationGraphExamplePreservesTenantKeysAndOrdering() {
        projects.insert(
                new ProjectGraph.Project("acme", 1, "Roadmap"))
                .execute();
        users.insert(new ProjectGraph.User("acme", 7, "Alice")).execute();
        members.insert(new ProjectGraph.Member("acme", 1, 7)).execute();
        tasks.insert(new ProjectGraph.Task(
                "acme", 0, 1, 7L, "First")).execute();
        tasks.insert(new ProjectGraph.Task(
                "acme", 0, 1, 7L, "Second")).execute();

        RelationResult<ProjectGraph.Project> graph = projects.select()
                .where(Schema.Projects.TENANT_ID.eq("acme"))
                .orderBy(Schema.Projects.ID.asc())
                .with(Repositories.Relations.TASKS)
                .with(Repositories.Relations.MEMBERS)
                .fetch();

        ProjectGraph.Project project = graph.roots().getFirst();
        assertEquals(
                List.of("First", "Second"),
                graph.related(Repositories.Relations.TASKS, project).stream()
                        .map(ProjectGraph.Task::title)
                        .toList());
        assertEquals("Alice", graph.one(
                Repositories.Relations.ASSIGNEE,
                graph.related(Repositories.Relations.TASKS, project).getFirst())
                .orElseThrow().name());
        assertEquals(
                List.of("Alice"),
                graph.related(Repositories.Relations.MEMBERS, project).stream()
                        .map(ProjectGraph.User::name)
                        .toList());
    }

    @Test
    void mysqlReturningFailureIsDocumentedBeforeJdbc() {
        var unsupported = new Drizzql(
                dataSource(),
                Dialects.MYSQL_84);
        Repositories.TaskRepository mysqlTasks =
                new Repositories.TaskRepository(unsupported);

        assertThrows(
                UnsupportedDialectFeatureException.class,
                () -> mysqlTasks.insert(new ProjectGraph.Task(
                        "acme", 0, 1, null, "Unsupported"))
                        .returning());
    }

    @Test
    void documentedSqlAndBindSnapshotsMatchTheRenderer() {
        RenderedQuery page = Select.from(Schema.Tasks.TABLE)
                .select(Schema.Tasks.ID, Schema.Tasks.TITLE)
                .where(Schema.Tasks.TENANT_ID.eq("acme"))
                .andWhere(Schema.Tasks.PROJECT_ID.eq(42L))
                .orderBy(Schema.Tasks.ID.asc())
                .limit(20)
                .render(Dialects.SQLITE);

        assertEquals(
                "SELECT \"tasks\".\"id\", \"tasks\".\"title\" FROM \"tasks\" "
                        + "WHERE (\"tasks\".\"tenant_id\" = ? "
                        + "AND \"tasks\".\"project_id\" = ?) "
                        + "ORDER BY \"tasks\".\"id\" ASC LIMIT ?",
                page.sql());
        assertEquals(
                List.of("acme", 42L, 20L),
                page.binds().stream().map(bind -> bind.value()).toList());

        RenderedQuery mysqlUpsert = Insert.into(Schema.Tasks.TABLE)
                .set(Schema.Tasks.ID, 7L)
                .set(Schema.Tasks.TITLE, "incoming")
                .onDuplicateKeyUpdate(
                        ConflictUpdate.any()
                                .set(
                                        Schema.Tasks.TITLE,
                                        Schema.Tasks.TITLE.excluded()))
                .render(Dialects.MYSQL_84);
        assertEquals(
                "INSERT INTO `tasks` (`id`, `title`) VALUES (?, ?) "
                        + "ON DUPLICATE KEY UPDATE `title` = VALUES(`title`)",
                mysqlUpsert.sql());
    }

    private javax.sql.DataSource dataSource() {
        SQLiteDataSource dataSource = new SQLiteDataSource();
        dataSource.setUrl("jdbc:sqlite:" + directory.resolve("unsupported.sqlite"));
        return dataSource;
    }
}
