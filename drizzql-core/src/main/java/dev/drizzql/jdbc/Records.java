package dev.drizzql.jdbc;

public final class Records {
    private Records() {
    }

    public static <T> RowMapper<T> mapper(Class<T> recordClass) {
        return new RecordMapper<>(recordClass);
    }
}
