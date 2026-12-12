package dev.drizzql.sql;

import java.util.Objects;

public record DialectCapabilities(
        char identifierQuote,
        PaginationStyle paginationStyle,
        boolean supportsReturnedRows,
        int returnedColumnLimit,
        boolean supportsGeneratedKeys,
        int bindLimit,
        ConflictStyle conflictStyle,
        boolean conflictUpdateRequiresTarget) {
    public DialectCapabilities {
        if (returnedColumnLimit < 0) {
            throw new IllegalArgumentException("returnedColumnLimit must not be negative");
        }
        if (bindLimit <= 0) {
            throw new IllegalArgumentException("bindLimit must be positive");
        }
        Objects.requireNonNull(conflictStyle, "conflictStyle");
    }

    public DialectCapabilities(
            char identifierQuote,
            PaginationStyle paginationStyle,
            boolean supportsReturnedRows,
            int returnedColumnLimit,
            boolean supportsGeneratedKeys,
            int bindLimit) {
        this(identifierQuote, paginationStyle, supportsReturnedRows, returnedColumnLimit,
                supportsGeneratedKeys, bindLimit, ConflictStyle.ON_CONFLICT, true);
    }

    public enum PaginationStyle {
        LIMIT_OFFSET,
        FETCH_FIRST
    }

    public enum ConflictStyle {
        ON_CONFLICT,
        ON_DUPLICATE_KEY
    }
}
