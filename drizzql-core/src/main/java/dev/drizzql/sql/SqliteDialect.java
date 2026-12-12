package dev.drizzql.sql;

public final class SqliteDialect implements Dialect {
    private static final DialectCapabilities CAPABILITIES = new DialectCapabilities(
            '"',
            DialectCapabilities.PaginationStyle.LIMIT_OFFSET,
            true,
            Integer.MAX_VALUE,
            true,
            999,
            DialectCapabilities.ConflictStyle.ON_CONFLICT,
            false);

    @Override
    public String id() {
        return "sqlite";
    }

    @Override
    public String displayName() {
        return "SQLite";
    }

    @Override
    public DialectCapabilities capabilities() {
        return CAPABILITIES;
    }
}
