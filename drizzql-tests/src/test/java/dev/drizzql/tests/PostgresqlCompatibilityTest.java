package dev.drizzql.tests;

import dev.drizzql.sql.Dialect;
import dev.drizzql.sql.Dialects;
import javax.sql.DataSource;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.api.condition.DisabledIfEnvironmentVariable;
import org.postgresql.ds.PGSimpleDataSource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@DisabledIfEnvironmentVariable(named = "DRIZZQL_POSTGRES_URL", matches = ".+")
final class PostgresqlCompatibilityTest extends EngineCompatibilityTck {
    @Container
    static final PostgreSQLContainer<?> POSTGRES =
            new PostgreSQLContainer<>("postgres:17.12")
                    .withDatabaseName("drizzql")
                    .withUsername("drizzql")
                    .withPassword("drizzql");

    @Override
    protected DataSource dataSource() {
        PGSimpleDataSource dataSource = new PGSimpleDataSource();
        dataSource.setUrl(POSTGRES.getJdbcUrl());
        dataSource.setUser(POSTGRES.getUsername());
        dataSource.setPassword(POSTGRES.getPassword());
        return dataSource;
    }

    @Override
    protected Dialect dialect() {
        return Dialects.POSTGRESQL;
    }

    @Override
    protected String createTableSql() {
        return """
                CREATE TABLE compat_tasks (
                  id BIGSERIAL PRIMARY KEY,
                  title TEXT NOT NULL,
                  status TEXT NOT NULL,
                  external_id UUID NOT NULL,
                  created_at TIMESTAMPTZ NOT NULL
                )
                """;
    }
}
