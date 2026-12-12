package dev.drizzql.sql;

public final class MysqlDialect implements Dialect {
    private static final DialectCapabilities CAPABILITIES = new DialectCapabilities(
            '`',
            DialectCapabilities.PaginationStyle.LIMIT_OFFSET,
            false,
            0,
            true,
            65535,
            DialectCapabilities.ConflictStyle.ON_DUPLICATE_KEY,
            false);

    @Override
    public String id() {
        return "mysql";
    }

    @Override
    public String displayName() {
        return "MySQL 8.4";
    }

    @Override
    public DialectCapabilities capabilities() {
        return CAPABILITIES;
    }
}
