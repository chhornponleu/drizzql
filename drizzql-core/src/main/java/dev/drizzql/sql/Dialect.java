package dev.drizzql.sql;

import java.util.Objects;

public interface Dialect {
    String id();

    String displayName();

    DialectCapabilities capabilities();

    default String quoteIdentifier(String identifier) {
        Objects.requireNonNull(identifier, "identifier");
        char quote = capabilities().identifierQuote();
        if (identifier.indexOf(quote) >= 0) {
            throw new IllegalArgumentException("Identifier contains the quote character: " + identifier);
        }
        return quote + identifier + quote;
    }
}
