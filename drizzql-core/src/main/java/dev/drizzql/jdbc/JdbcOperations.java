package dev.drizzql.jdbc;

import dev.drizzql.query.Bind;
import dev.drizzql.query.Delete;
import dev.drizzql.query.Insert;
import dev.drizzql.query.RenderedQuery;
import dev.drizzql.query.Select;
import dev.drizzql.query.Update;
import dev.drizzql.schema.Column;
import dev.drizzql.sql.Dialect;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

final class JdbcOperations {
    private final Connection connection;
    private final Dialect dialect;
    private final CodecRegistry codecs;
    private final QueryLogger queryLogger;

    JdbcOperations(Connection connection, Dialect dialect, CodecRegistry codecs, QueryLogger queryLogger) {
        this.connection = Objects.requireNonNull(connection, "connection");
        this.dialect = Objects.requireNonNull(dialect, "dialect");
        this.codecs = Objects.requireNonNull(codecs, "codecs");
        this.queryLogger = Objects.requireNonNull(queryLogger, "queryLogger");
    }

    Dialect dialect() {
        return dialect;
    }

    CodecRegistry codecs() {
        return codecs;
    }

    QueryLogger queryLogger() {
        return queryLogger;
    }

    <T> List<T> select(Select query, RowMapper<T> mapper) {
        RenderedQuery rendered = query.render(dialect);
        return execute(rendered, "SELECT", () -> {
            try (PreparedStatement statement = prepare(rendered);
                 ResultSet resultSet = statement.executeQuery()) {
                return map(resultSet, query.projections(), mapper);
            }
        });
    }

    <T> List<T> insertReturning(Insert query, RowMapper<T> mapper) {
        RenderedQuery rendered = query.render(dialect);
        if (rendered.returnedColumns().isEmpty()) {
            throw new IllegalArgumentException("Insert does not request returned columns");
        }
        return execute(rendered, "INSERT RETURNING", () -> {
            try (PreparedStatement statement = prepare(rendered);
                 ResultSet resultSet = statement.executeQuery()) {
                return mapReturned(resultSet, rendered.returnedColumns(), mapper);
            }
        });
    }

    <K> K insertGeneratedKey(Insert query, Column<K> keyColumn) {
        RenderedQuery rendered = query.render(dialect);
        if (!rendered.requestsGeneratedKey()) {
            throw new IllegalArgumentException("Insert does not request a generated key");
        }
        if (rendered.generatedKey() != keyColumn) {
            throw new IllegalArgumentException("Generated key request and read column do not match");
        }
        return execute(rendered, "INSERT generated-key operation", () -> {
            try (PreparedStatement statement = prepare(rendered, true)) {
                statement.executeUpdate();
                try (ResultSet keys = statement.getGeneratedKeys()) {
                    if (!keys.next()) {
                        throw new DataAccessException("The generated-key INSERT returned no key");
                    }
                    int keyIndex = 1;
                    java.sql.ResultSetMetaData metadata = keys.getMetaData();
                    boolean matched = false;
                    for (int index = 1; index <= metadata.getColumnCount(); index++) {
                        if (metadata.getColumnLabel(index).equalsIgnoreCase(keyColumn.name())) {
                            keyIndex = index;
                            matched = true;
                            break;
                        }
                    }
                    if (!matched && metadata.getColumnCount() != 1) {
                        throw new DataAccessException("Generated-key result did not contain column "
                                + keyColumn.name());
                    }
                    return codecs.read(keys, keyIndex, keyColumn.javaType(), keyColumn.sqlType(), dialect);
                }
            }
        });
    }

    int update(Update query) {
        RenderedQuery rendered = query.render(dialect);
        if (!rendered.returnedColumns().isEmpty()) {
            throw new IllegalArgumentException("Use an explicit RETURNING operation for returned rows");
        }
        return executeUpdate(rendered, "UPDATE");
    }

    int delete(Delete query) {
        RenderedQuery rendered = query.render(dialect);
        if (!rendered.returnedColumns().isEmpty()) {
            throw new IllegalArgumentException("Use an explicit RETURNING operation for returned rows");
        }
        return executeUpdate(rendered, "DELETE");
    }

    int insert(Insert query) {
        RenderedQuery rendered = query.render(dialect);
        if (!rendered.returnedColumns().isEmpty() || rendered.requestsGeneratedKey()) {
            throw new IllegalArgumentException("Use an explicit returned-row or generated-key operation");
        }
        return executeUpdate(rendered, "INSERT");
    }

    private int executeUpdate(RenderedQuery rendered, String operation) {
        return execute(rendered, operation, () -> {
            try (PreparedStatement statement = prepare(rendered)) {
                return statement.executeUpdate();
            }
        });
    }

    private <T> T execute(RenderedQuery rendered, String operation, SqlOperation<T> action) {
        boolean logging = queryLogger != QueryLogger.none();
        if (logging) {
            queryLogger.log(rendered.sql(), rendered.binds());
        }
        long start = logging ? System.nanoTime() : 0;
        Throwable failure = null;
        try {
            return action.run();
        } catch (SQLException exception) {
            DataAccessException wrapped = new DataAccessException(operation + " failed: " + rendered.sql(), exception);
            failure = wrapped;
            throw wrapped;
        } catch (RuntimeException | Error exception) {
            failure = exception;
            throw exception;
        } finally {
            if (logging) {
                long elapsed = System.nanoTime() - start;
                try {
                    queryLogger.completed(new QueryMetrics(rendered.sql(), rendered.binds(), elapsed, failure == null));
                } catch (RuntimeException | Error loggerFailure) {
                    if (failure == null) {
                        throw loggerFailure;
                    }
                    if (loggerFailure != failure) {
                        failure.addSuppressed(loggerFailure);
                    }
                }
            }
        }
    }

    @FunctionalInterface
    private interface SqlOperation<T> {
        T run() throws SQLException;
    }

    private PreparedStatement prepare(RenderedQuery rendered) throws SQLException {
        return prepare(rendered, false);
    }

    private PreparedStatement prepare(RenderedQuery rendered, boolean generatedKeys) throws SQLException {
        PreparedStatement statement = generatedKeys
                ? connection.prepareStatement(rendered.sql(), Statement.RETURN_GENERATED_KEYS)
                : connection.prepareStatement(rendered.sql());
        boolean success = false;
        try {
            for (int index = 0; index < rendered.binds().size(); index++) {
                Bind<?> bind = rendered.binds().get(index);
                codecs.bind(statement, index + 1, bind.value(), bind.javaType(), bind.sqlType(), dialect);
            }
            success = true;
            return statement;
        } finally {
            if (!success) {
                statement.close();
            }
        }
    }

    private <T> List<T> map(
            ResultSet resultSet,
            List<dev.drizzql.query.Projection<?>> projections,
            RowMapper<T> mapper) throws SQLException {
        Objects.requireNonNull(mapper, "mapper");
        List<T> results = new ArrayList<>();
        int rowNumber = 0;
        Row.Plan plan = null;
        while (resultSet.next()) {
            if (plan == null) {
                plan = Row.plan(resultSet, projections, codecs, dialect);
            }
            results.add(mapper.map(plan.read(resultSet), rowNumber++));
        }
        return results;
    }

    private <T> List<T> mapReturned(
            ResultSet resultSet,
            List<Column<?>> columns,
            RowMapper<T> mapper) throws SQLException {
        Objects.requireNonNull(mapper, "mapper");
        List<T> results = new ArrayList<>();
        int rowNumber = 0;
        Row.Plan plan = null;
        while (resultSet.next()) {
            if (plan == null) {
                plan = Row.plan(resultSet, Row.columnProjections(columns), codecs, dialect);
            }
            results.add(mapper.map(plan.read(resultSet), rowNumber++));
        }
        return results;
    }
}
