package dev.drizzql.tests;

import dev.drizzql.sql.Dialect;
import dev.drizzql.sql.Dialects;
import javax.sql.DataSource;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.postgresql.ds.PGSimpleDataSource;

@Tag("compatibility")
@EnabledIfEnvironmentVariable(named = "DRIZZQL_POSTGRES_URL", matches = ".+")
final class LocalPostgresqlCompatibilityTest extends EngineCompatibilityTck {
    @Override
    protected DataSource dataSource() {
        PGSimpleDataSource dataSource = new PGSimpleDataSource();
        dataSource.setUrl(System.getenv("DRIZZQL_POSTGRES_URL"));
        dataSource.setUser(System.getenv().getOrDefault("DRIZZQL_POSTGRES_USER", "postgres"));
        dataSource.setPassword(System.getenv().getOrDefault("DRIZZQL_POSTGRES_PASSWORD", ""));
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
