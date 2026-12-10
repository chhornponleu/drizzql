package dev.drizzql.jdbc;

final class DrizzqlFailure {
    private DrizzqlFailure() {
    }

    static <T> T rethrow(Throwable throwable) {
        if (throwable instanceof Error error) {
            throw error;
        }
        if (throwable instanceof RuntimeException runtimeException) {
            throw runtimeException;
        }
        throw new DataAccessException("Nested transaction failed", throwable);
    }
}
