package dev.drizzql.kit;

import dev.drizzql.sql.Dialect;
import dev.drizzql.sql.Dialects;
import java.io.PrintWriter;
import java.lang.reflect.Constructor;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import javax.sql.DataSource;

public final class SchemaKitCli {
    private SchemaKitCli() {
    }

    public static void main(String[] args) throws Exception {
        if (args.length == 0 || (!args[0].equals("generate") && !args[0].equals("check"))) {
            throw new IllegalArgumentException(
                    "Usage: SchemaKitCli <generate|check> --provider CLASS --url JDBC_URL "
                            + "--dialect postgresql|mysql|sqlite [--user USER] [--password PASSWORD] "
                            + "[--output FILE]");
        }
        Map<String, String> options = options(args);
        String command = args[0];
        SchemaProvider provider = loadProvider(required(options, "provider"));
        Dialect dialect = dialect(required(options, "dialect"));
        SimpleDataSource dataSource = new SimpleDataSource(
                required(options, "url"),
                options.get("user"),
                options.get("password"));
        SchemaKit kit = new SchemaKit(dataSource, provider.schema(), dialect);
        if (command.equals("generate")) {
            MigrationPlan plan = kit.generate();
            if (plan.reviewItems().isEmpty()) {
                write(options.get("output"), plan.sql());
            } else {
                try (PrintWriter error = new PrintWriter(System.err, true)) {
                    plan.reviewItems().forEach(item -> error.println(
                            "REVIEW [" + item.kind() + "] " + item.object() + ": " + item.message()));
                }
                throw new IllegalStateException("Generation produced review items and no SQL was written");
            }
        } else {
            List<SchemaDrift> drift = kit.check();
            if (!drift.isEmpty()) {
                try (PrintWriter error = new PrintWriter(System.err, true)) {
                    drift.forEach(item -> error.println(
                            "DRIFT [" + item.kind() + "] " + item.object() + ": " + item.message()));
                }
                throw new IllegalStateException("Schema drift detected");
            }
            write(options.get("output"), "Schema matches.\n");
        }
    }

    private static SchemaProvider loadProvider(String className) throws Exception {
        Class<?> type = Class.forName(className);
        if (!SchemaProvider.class.isAssignableFrom(type)) {
            throw new IllegalArgumentException(className + " does not implement SchemaProvider");
        }
        Constructor<?> constructor = type.getDeclaredConstructor();
        if (!constructor.trySetAccessible()) {
            throw new IllegalAccessException("Cannot access " + className + " constructor");
        }
        return (SchemaProvider) constructor.newInstance();
    }

    private static Dialect dialect(String value) {
        return switch (value.toLowerCase()) {
            case "postgresql", "postgres" -> Dialects.POSTGRESQL;
            case "mysql", "mysql8.4" -> Dialects.MYSQL_84;
            case "sqlite" -> Dialects.SQLITE;
            default -> throw new IllegalArgumentException("Unknown dialect " + value);
        };
    }

    private static Map<String, String> options(String[] args) {
        Map<String, String> result = new HashMap<>();
        for (int index = 1; index < args.length; index += 2) {
            String key = args[index];
            if (!key.startsWith("--") || index + 1 >= args.length) {
                throw new IllegalArgumentException("Expected --name value option at " + key);
            }
            result.put(key.substring(2), args[index + 1]);
        }
        return result;
    }

    private static String required(Map<String, String> options, String key) {
        String value = options.get(key);
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("Missing --" + key);
        }
        return value;
    }

    private static void write(String output, String content) throws Exception {
        if (output == null) {
            System.out.print(content);
        } else {
            Files.writeString(Path.of(output), content);
        }
    }

    private record SimpleDataSource(String url, String user, String password) implements DataSource {
        @Override
        public Connection getConnection() throws SQLException {
            return DriverManager.getConnection(url, user, password);
        }

        @Override
        public Connection getConnection(String username, String password) throws SQLException {
            return DriverManager.getConnection(url, username, password);
        }

        @Override
        public java.io.PrintWriter getLogWriter() {
            throw new UnsupportedOperationException();
        }

        @Override
        public void setLogWriter(java.io.PrintWriter out) {
            throw new UnsupportedOperationException();
        }

        @Override
        public void setLoginTimeout(int seconds) {
            throw new UnsupportedOperationException();
        }

        @Override
        public int getLoginTimeout() {
            return 0;
        }

        @Override
        public java.util.logging.Logger getParentLogger() {
            throw new UnsupportedOperationException();
        }

        @Override
        public <T> T unwrap(Class<T> iface) throws SQLException {
            throw new SQLException("Cannot unwrap to " + iface.getTypeName());
        }

        @Override
        public boolean isWrapperFor(Class<?> iface) {
            return false;
        }
    }
}
