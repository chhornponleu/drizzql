package dev.drizzql.sql;

public final class PostgresqlDialect implements Dialect {
    private static final DialectCapabilities CAPABILITIES = new DialectCapabilities(
            '"',
            DialectCapabilities.PaginationStyle.LIMIT_OFFSET,
            true,
            Integer.MAX_VALUE,
            true,
            32767,
            DialectCapabilities.ConflictStyle.ON_CONFLICT,
            true);

    @Override
    public String id() {
        return "postgresql";
    }

    @Override
    public String displayName() {
        return "PostgreSQL";
    }

    @Override
    public DialectCapabilities capabilities() {
        return CAPABILITIES;
    }
}
