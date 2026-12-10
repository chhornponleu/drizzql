package dev.drizzql.sql;

public final class Dialects {
    public static final Dialect POSTGRESQL = new PostgresqlDialect();
    public static final Dialect MYSQL_84 = new MysqlDialect();
    public static final Dialect SQLITE = new SqliteDialect();

    private Dialects() {
    }
}
