package dev.drizzql.spring;

import dev.drizzql.jdbc.DataAccessException;
import dev.drizzql.sql.Dialect;
import dev.drizzql.sql.Dialects;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.SQLException;
import javax.sql.DataSource;
import org.springframework.jdbc.datasource.DataSourceUtils;

public final class DialectDiscovery {
    private DialectDiscovery() {
    }

    public static Dialect from(String configured) {
        if (configured == null || configured.isBlank()) {
            return null;
        }
        return switch (configured.trim().toLowerCase()) {
            case "postgresql", "postgres", "pg" -> Dialects.POSTGRESQL;
            case "mysql", "mysql8", "mysql_84", "mysql-8.4" -> Dialects.MYSQL_84;
            case "sqlite" -> Dialects.SQLITE;
            default -> throw new IllegalArgumentException("Unknown Drizzql dialect '" + configured + "'");
        };
    }

    public static Dialect discover(DataSource dataSource) {
        Connection connection = DataSourceUtils.getConnection(dataSource);
        try {
            DatabaseMetaData metadata = connection.getMetaData();
            String name = metadata.getDatabaseProductName().toLowerCase();
            if (name.contains("postgresql")) {
                return Dialects.POSTGRESQL;
            }
            if (name.contains("mysql") || name.contains("mariadb")) {
                return Dialects.MYSQL_84;
            }
            if (name.contains("sqlite")) {
                return Dialects.SQLITE;
            }
            throw new IllegalStateException("No Drizzql dialect is registered for " + name);
        } catch (SQLException exception) {
            throw new DataAccessException("Cannot infer Drizzql dialect from JDBC metadata", exception);
        } finally {
            DataSourceUtils.releaseConnection(connection, dataSource);
        }
    }
}
