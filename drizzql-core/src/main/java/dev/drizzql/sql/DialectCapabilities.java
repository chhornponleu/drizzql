package dev.drizzql.sql;

public record DialectCapabilities(
        char identifierQuote,
        PaginationStyle paginationStyle,
        boolean supportsReturnedRows,
        int returnedColumnLimit,
        boolean supportsGeneratedKeys,
        int bindLimit) {
    public DialectCapabilities {
        if (returnedColumnLimit < 0) {
            throw new IllegalArgumentException("returnedColumnLimit must not be negative");
        }
        if (bindLimit <= 0) {
            throw new IllegalArgumentException("bindLimit must be positive");
        }
    }

    public enum PaginationStyle {
        LIMIT_OFFSET,
        FETCH_FIRST
    }
}
