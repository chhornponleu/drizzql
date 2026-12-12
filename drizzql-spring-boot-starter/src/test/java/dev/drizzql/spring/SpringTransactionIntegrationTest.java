package dev.drizzql.spring;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import dev.drizzql.jdbc.Records;
import dev.drizzql.query.Select;
import dev.drizzql.repository.DrizzqlRepository;
import dev.drizzql.schema.ComparableColumn;
import dev.drizzql.schema.Key;
import dev.drizzql.schema.StringColumn;
import dev.drizzql.schema.Table;
import dev.drizzql.sql.Dialects;
import java.nio.file.Path;
import java.sql.Statement;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.sqlite.SQLiteDataSource;

final class SpringTransactionIntegrationTest {
    @TempDir
    Path temporaryDirectory;

    private SpringManagedDrizzql db;
    private JdbcTemplate jdbc;
    private TransactionTemplate outerTransactions;
    private SpringTaskRepository tasks;

    @BeforeEach
    void setUp() throws Exception {
        SQLiteDataSource dataSource = new SQLiteDataSource();
        dataSource.setUrl("jdbc:sqlite:" + temporaryDirectory.resolve("spring.sqlite"));
        dataSource.setEnforceForeignKeys(true);
        try (var connection = dataSource.getConnection();
             Statement statement = connection.createStatement()) {
            statement.execute("""
                    CREATE TABLE spring_tasks (
                      id INTEGER PRIMARY KEY AUTOINCREMENT,
                      title TEXT NOT NULL
                    )
                    """);
        }
        DataSourceTransactionManager transactionManager = new DataSourceTransactionManager(dataSource);
        db = new SpringManagedDrizzql(
                new SpringConnectionManager(dataSource),
                Dialects.SQLITE,
                transactionManager);
        jdbc = new JdbcTemplate(dataSource);
        outerTransactions = new TransactionTemplate(transactionManager);
        tasks = new SpringTaskRepository(db);
    }

    @Test
    void rollsBackDrizzqlAndJdbcTemplateWritesTogether() {
        assertThrows(IllegalStateException.class, () -> db.transaction(tx -> {
            tasks.using(tx).insert(new SpringTask(0, "drizzql")).execute();
            jdbc.update("INSERT INTO spring_tasks(title) VALUES (?)", "jdbc-template");
            throw new IllegalStateException("rollback");
        }));

        assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM spring_tasks", Integer.class));
    }

    @Test
    void commitsStandaloneAndParticipatesInExistingTransaction() {
        db.transaction(tx -> {
            tasks.using(tx).insert(new SpringTask(0, "standalone")).execute();
            jdbc.update("INSERT INTO spring_tasks(title) VALUES (?)", "standalone-jdbc");
            return null;
        });
        assertEquals(2, count());

        assertThrows(IllegalStateException.class, () -> outerTransactions.executeWithoutResult(status -> {
            jdbc.update("INSERT INTO spring_tasks(title) VALUES (?)", "outer");
            db.transaction(tx -> {
                tasks.using(tx).insert(new SpringTask(0, "inner")).execute();
                return null;
            });
            throw new IllegalStateException("outer rollback");
        }));
        assertEquals(2, count());
    }

    @Test
    void savepointBackedNestedFailureCanBeCaughtByOuterCaller() {
        db.transaction(outer -> {
            tasks.using(outer).insert(new SpringTask(0, "outer")).execute();
            assertThrows(IllegalStateException.class, () -> outer.transaction(inner -> {
                tasks.using(inner).insert(new SpringTask(0, "nested")).execute();
                throw new IllegalStateException("nested");
            }));
            return null;
        });

        assertEquals(1, count());
        assertEquals("outer", db.select(
                Select.from(SpringTasks.TABLE).select(SpringTasks.ID, SpringTasks.TITLE),
                Records.mapper(SpringTask.class)).getFirst().title());
    }

    @Test
    void infersDialectFromJdbcMetadata() {
        SQLiteDataSource dataSource = new SQLiteDataSource();
        dataSource.setUrl("jdbc:sqlite:" + temporaryDirectory.resolve("discovery.sqlite"));

        assertEquals(Dialects.SQLITE.id(), DialectDiscovery.discover(dataSource).id());
        assertEquals(Dialects.POSTGRESQL.id(), DialectDiscovery.from("postgresql").id());
        assertThrows(IllegalArgumentException.class, () -> DialectDiscovery.from("unknown"));
    }

    private int count() {
        Integer count = jdbc.queryForObject("SELECT count(*) FROM spring_tasks", Integer.class);
        return count == null ? 0 : count;
    }

    record SpringTask(long id, String title) {
    }

    static final class SpringTaskRepository extends DrizzqlRepository<SpringTask> {
        SpringTaskRepository(SpringManagedDrizzql db) {
            super(db, SpringTasks.TABLE);
        }
    }

    static final class SpringTasks extends Table {
        static final SpringTasks TABLE = new SpringTasks();
        static final ComparableColumn<Long> ID = TABLE.id;
        static final StringColumn TITLE = TABLE.title;
        private final ComparableColumn<Long> id;
        private final StringColumn title;
        private final Key key;

        SpringTasks() {
            super("spring_tasks");
            id = generatedBigintColumn("id");
            title = varcharColumn("title", false);
            key = primaryKey(id);
        }
    }
}
