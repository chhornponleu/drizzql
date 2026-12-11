package dev.drizzql.jdbc;

import dev.drizzql.schema.SqlType;
import dev.drizzql.sql.Dialect;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.atomic.AtomicLong;

public final class CodecRegistry {
    private static final AtomicLong NEXT_CONFIGURATION = new AtomicLong();
    private static final List<JdbcCodec<?>> DEFAULT_CODECS = List.of(
            new EnumCodec(),
            new UuidCodec(),
            new InstantCodec(),
            new PostgresqlJsonbCodec(),
            new BasicCodec());

    private final List<JdbcCodec<?>> codecs;
    private final ConcurrentMap<CodecKey, JdbcCodec<?>> selected = new ConcurrentHashMap<>();
    private final long configurationId;

    private CodecRegistry(List<JdbcCodec<?>> codecs) {
        this.codecs = List.copyOf(codecs);
        this.configurationId = NEXT_CONFIGURATION.incrementAndGet();
    }

    public static CodecRegistry defaults() {
        return new CodecRegistry(DEFAULT_CODECS);
    }

    public CodecRegistry withCodec(JdbcCodec<?> codec) {
        Objects.requireNonNull(codec, "codec");
        List<JdbcCodec<?>> next = new ArrayList<>();
        next.add(codec);
        next.addAll(codecs);
        return new CodecRegistry(next);
    }

    public long configurationId() {
        return configurationId;
    }

    @SuppressWarnings("unchecked")
    <T> void bind(
            PreparedStatement statement,
            int parameterIndex,
            T value,
            Class<?> javaType,
            SqlType sqlType,
            Dialect dialect) throws SQLException {
        if (value == null) {
            statement.setNull(parameterIndex, sqlType.jdbcType());
            return;
        }
        JdbcCodec<Object> codec = (JdbcCodec<Object>) select((Class<Object>) javaType, sqlType, dialect);
        codec.bind(statement, parameterIndex, value, sqlType, dialect);
    }

    @SuppressWarnings("unchecked")
    <T> T read(
            ResultSet resultSet,
            int columnIndex,
            Class<T> javaType,
            SqlType sqlType,
            Dialect dialect) throws SQLException {
        if (resultSet.getObject(columnIndex) == null) {
            return null;
        }
        JdbcCodec<T> codec = (JdbcCodec<T>) select(javaType, sqlType, dialect);
        return codec.read(resultSet, columnIndex, javaType, sqlType, dialect);
    }

    @SuppressWarnings("unchecked")
    <T> ColumnReader<T> reader(Class<T> javaType, SqlType sqlType, Dialect dialect) {
        JdbcCodec<T> codec = (JdbcCodec<T>) select(javaType, sqlType, dialect);
        return new ColumnReader<>(codec, javaType, sqlType, dialect, codec instanceof BasicCodec);
    }

    static final class ColumnReader<T> {
        private final JdbcCodec<T> codec;
        private final Class<T> javaType;
        private final SqlType sqlType;
        private final Dialect dialect;
        private final boolean wasNullSafe;

        private ColumnReader(JdbcCodec<T> codec, Class<T> javaType, SqlType sqlType, Dialect dialect,
                             boolean wasNullSafe) {
            this.codec = codec;
            this.javaType = javaType;
            this.sqlType = sqlType;
            this.dialect = dialect;
            this.wasNullSafe = wasNullSafe;
        }

        T read(ResultSet resultSet, int columnIndex) throws SQLException {
            if (wasNullSafe) {
                T value = codec.read(resultSet, columnIndex, javaType, sqlType, dialect);
                return resultSet.wasNull() ? null : value;
            }
            if (resultSet.getObject(columnIndex) == null) {
                return null;
            }
            return codec.read(resultSet, columnIndex, javaType, sqlType, dialect);
        }
    }

    private JdbcCodec<?> select(Class<?> javaType, SqlType sqlType, Dialect dialect) {
        CodecKey key = new CodecKey(javaType, sqlType, dialect.id());
        return selected.computeIfAbsent(key, ignored -> codecs.stream()
                .filter(codec -> codec.supports(javaType, sqlType, dialect))
                .findFirst()
                .orElseThrow(() -> new DataAccessException(
                        "No JDBC codec for " + javaType.getTypeName() + ", " + sqlType
                                + " on " + dialect.displayName())));
    }

    private record CodecKey(Class<?> javaType, SqlType sqlType, String dialect) {
    }

    private static final class EnumCodec implements JdbcCodec<Object> {
        @Override
        public boolean supports(Class<?> javaType, SqlType sqlType, Dialect dialect) {
            return javaType.isEnum()
                    && (sqlType == SqlType.VARCHAR || sqlType == SqlType.TEXT
                    || sqlType == SqlType.INTEGER || sqlType == SqlType.SMALLINT);
        }

        @Override
        public void bind(
                PreparedStatement statement,
                int parameterIndex,
                Object value,
                SqlType sqlType,
                Dialect dialect) throws SQLException {
            Enum<?> enumValue = (Enum<?>) value;
            if (sqlType == SqlType.INTEGER || sqlType == SqlType.SMALLINT) {
                statement.setInt(parameterIndex, enumValue.ordinal());
            } else {
                statement.setString(parameterIndex, enumValue.name());
            }
        }

        @Override
        @SuppressWarnings({"rawtypes", "unchecked"})
        public Object read(
                ResultSet resultSet,
                int columnIndex,
                Class<Object> javaType,
                SqlType sqlType,
                Dialect dialect) throws SQLException {
            Class rawEnum = javaType;
            if (sqlType == SqlType.INTEGER || sqlType == SqlType.SMALLINT) {
                int ordinal = resultSet.getInt(columnIndex);
                Object[] constants = rawEnum.getEnumConstants();
                if (ordinal < 0 || ordinal >= constants.length) {
                    throw new SQLException("Invalid " + javaType.getTypeName() + " ordinal " + ordinal);
                }
                return constants[ordinal];
            }
            return Enum.valueOf(rawEnum, resultSet.getString(columnIndex));
        }
    }

    private static final class UuidCodec implements JdbcCodec<UUID> {
        @Override
        public boolean supports(Class<?> javaType, SqlType sqlType, Dialect dialect) {
            return javaType == UUID.class && sqlType == SqlType.UUID;
        }

        @Override
        public void bind(
                PreparedStatement statement,
                int parameterIndex,
                UUID value,
                SqlType sqlType,
                Dialect dialect) throws SQLException {
            if (dialect.id().equals("postgresql")) {
                statement.setObject(parameterIndex, value);
            } else {
                statement.setString(parameterIndex, value.toString());
            }
        }

        @Override
        public UUID read(
                ResultSet resultSet,
                int columnIndex,
                Class<UUID> javaType,
                SqlType sqlType,
                Dialect dialect) throws SQLException {
            if (dialect.id().equals("postgresql")) {
                return resultSet.getObject(columnIndex, UUID.class);
            }
            return UUID.fromString(resultSet.getString(columnIndex));
        }
    }

    private static final class InstantCodec implements JdbcCodec<Instant> {
        @Override
        public boolean supports(Class<?> javaType, SqlType sqlType, Dialect dialect) {
            return javaType == Instant.class && sqlType == SqlType.TIMESTAMP;
        }

        @Override
        public void bind(
                PreparedStatement statement,
                int parameterIndex,
                Instant value,
                SqlType sqlType,
                Dialect dialect) throws SQLException {
            if (dialect.id().equals("sqlite")) {
                statement.setLong(parameterIndex, value.toEpochMilli());
            } else if (dialect.id().equals("postgresql")) {
                statement.setObject(parameterIndex, value.atOffset(ZoneOffset.UTC));
            } else {
                statement.setTimestamp(parameterIndex, Timestamp.from(value));
            }
        }

        @Override
        public Instant read(
                ResultSet resultSet,
                int columnIndex,
                Class<Instant> javaType,
                SqlType sqlType,
                Dialect dialect) throws SQLException {
            if (dialect.id().equals("sqlite")) {
                return Instant.ofEpochMilli(resultSet.getLong(columnIndex));
            }
            Timestamp timestamp = resultSet.getTimestamp(columnIndex);
            return timestamp == null ? null : timestamp.toInstant();
        }
    }

    private static final class PostgresqlJsonbCodec implements JdbcCodec<String> {
        @Override
        public boolean supports(Class<?> javaType, SqlType sqlType, Dialect dialect) {
            return javaType == String.class && sqlType == SqlType.JSONB && dialect.id().equals("postgresql");
        }

        @Override
        public void bind(
                PreparedStatement statement,
                int parameterIndex,
                String value,
                SqlType sqlType,
                Dialect dialect) throws SQLException {
            statement.setObject(parameterIndex, value, Types.OTHER);
        }

        @Override
        public String read(
                ResultSet resultSet,
                int columnIndex,
                Class<String> javaType,
                SqlType sqlType,
                Dialect dialect) throws SQLException {
            return resultSet.getString(columnIndex);
        }
    }

    private static final class BasicCodec implements JdbcCodec<Object> {
        @Override
        public boolean supports(Class<?> javaType, SqlType sqlType, Dialect dialect) {
            return javaType == String.class
                    || javaType == Boolean.class
                    || javaType == Short.class
                    || javaType == Integer.class
                    || javaType == Long.class
                    || javaType == Float.class
                    || javaType == Double.class
                    || javaType == byte[].class
                    || javaType == LocalDate.class
                    || javaType == LocalTime.class;
        }

        @Override
        public void bind(
                PreparedStatement statement,
                int parameterIndex,
                Object value,
                SqlType sqlType,
                Dialect dialect) throws SQLException {
            statement.setObject(parameterIndex, value, sqlType.jdbcType());
        }

        @Override
        public Object read(
                ResultSet resultSet,
                int columnIndex,
                Class<Object> javaType,
                SqlType sqlType,
                Dialect dialect) throws SQLException {
            if (javaType.equals(String.class)) {
                return resultSet.getString(columnIndex);
            }
            if (javaType.equals(Boolean.class)) {
                return resultSet.getBoolean(columnIndex);
            }
            if (javaType.equals(Short.class)) {
                return resultSet.getShort(columnIndex);
            }
            if (javaType.equals(Integer.class)) {
                return resultSet.getInt(columnIndex);
            }
            if (javaType.equals(Long.class)) {
                return resultSet.getLong(columnIndex);
            }
            if (javaType.equals(Float.class)) {
                return resultSet.getFloat(columnIndex);
            }
            if (javaType.equals(Double.class)) {
                return resultSet.getDouble(columnIndex);
            }
            if (javaType.equals(byte[].class)) {
                return resultSet.getBytes(columnIndex);
            }
            if (javaType.equals(LocalDate.class)) {
                return resultSet.getObject(columnIndex, LocalDate.class);
            }
            if (javaType.equals(LocalTime.class)) {
                return resultSet.getObject(columnIndex, LocalTime.class);
            }
            throw new SQLException("Unsupported basic value type " + javaType.getTypeName());
        }
    }
}
