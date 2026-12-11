package dev.drizzql.jdbc;

import java.util.Objects;

public final class Records {
    private static final ClassValue<RecordMapper<?>> MAPPERS = new ClassValue<>() {
        @Override
        protected RecordMapper<?> computeValue(Class<?> type) {
            return RecordMapper.create(type);
        }
    };

    private Records() {
    }

    @SuppressWarnings("unchecked")
    public static <T> RowMapper<T> mapper(Class<T> recordClass) {
        return (RecordMapper<T>) MAPPERS.get(Objects.requireNonNull(recordClass, "recordClass"));
    }
}
