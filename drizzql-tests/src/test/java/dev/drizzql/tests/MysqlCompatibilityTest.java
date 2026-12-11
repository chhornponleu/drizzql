package dev.drizzql.tests;

import com.mysql.cj.jdbc.MysqlDataSource;
import dev.drizzql.sql.Dialect;
import dev.drizzql.sql.Dialects;
import javax.sql.DataSource;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.api.condition.DisabledIfEnvironmentVariable;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@DisabledIfEnvironmentVariable(named = "DRIZZQL_MYSQL_URL", matches = ".+")
final class MysqlCompatibilityTest extends EngineCompatibilityTck {
    @Container
    static final MySQLContainer<?> MYSQL =
            new MySQLContainer<>("mysql:8.4.13")
                    .withDatabaseName("drizzql")
                    .withUsername("drizzql")
                    .withPassword("drizzql");

    @Override
    protected DataSource dataSource() {
        MysqlDataSource dataSource = new MysqlDataSource();
        dataSource.setUrl(MYSQL.getJdbcUrl());
        dataSource.setUser(MYSQL.getUsername());
        dataSource.setPassword(MYSQL.getPassword());
        return dataSource;
    }

    @Override
    protected Dialect dialect() {
        return Dialects.MYSQL_84;
    }

    @Override
    protected String createTableSql() {
        return """
                CREATE TABLE compat_tasks (
                  id BIGINT PRIMARY KEY AUTO_INCREMENT,
                  title VARCHAR(255) NOT NULL,
                  status VARCHAR(32) NOT NULL,
                  external_id CHAR(36) NOT NULL,
                  created_at DATETIME(6) NOT NULL
                )
                """;
    }
}
