package dev.drizzql.sql;

public final class UnsupportedDialectFeatureException extends IllegalStateException {
    public UnsupportedDialectFeatureException(String message) {
        super(message);
    }
}
