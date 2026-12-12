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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

final class JdbcOperations {
    private static final int MAX_CACHED_STATEMENTS = 16;

    private final Connection connection;
    private final Dialect dialect;
    private final CodecRegistry codecs;
    private final QueryLogger queryLogger;
    private final LinkedHashMap<String, PreparedStatement> statements;
    private final LinkedHashMap<String, PreparedStatement> generatedKeyStatements;
    private List<dev.drizzql.query.Projection<?>> cachedProjections;
    private Row.Plan cachedPlan;
    private String lastSql;
    private boolean lastGeneratedKeys;
    private PreparedStatement lastStatement;

    JdbcOperations(Connection connection, Dialect dialect, CodecRegistry codecs, QueryLogger queryLogger) {
        this(connection, dialect, codecs, queryLogger, false);
    }

    JdbcOperations(
            Connection connection,
            Dialect dialect,
            CodecRegistry codecs,
            QueryLogger queryLogger,
            boolean cacheStatements) {
        this.connection = Objects.requireNonNull(connection, "connection");
        this.dialect = Objects.requireNonNull(dialect, "dialect");
        this.codecs = Objects.requireNonNull(codecs, "codecs");
        this.queryLogger = Objects.requireNonNull(queryLogger, "queryLogger");
        this.statements = cacheStatements ? statementCache() : null;
        this.generatedKeyStatements = cacheStatements ? statementCache() : null;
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
            try (StatementHandle handle = prepare(rendered);
                 ResultSet resultSet = handle.statement().executeQuery()) {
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
            try (StatementHandle handle = prepare(rendered);
                 ResultSet resultSet = handle.statement().executeQuery()) {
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
            try (StatementHandle handle = prepare(rendered, true)) {
                PreparedStatement statement = handle.statement();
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

    <T> List<T> updateReturning(Update query, RowMapper<T> mapper) {
        RenderedQuery rendered = query.render(dialect);
        if (rendered.returnedColumns().isEmpty()) {
            throw new IllegalArgumentException("Update does not request returned columns");
        }
        return execute(rendered, "UPDATE RETURNING", () -> {
            try (StatementHandle handle = prepare(rendered);
                 ResultSet resultSet = handle.statement().executeQuery()) {
                return mapReturned(resultSet, rendered.returnedColumns(), mapper);
            }
        });
    }

    int[] updateBatch(List<Update> queries) {
        List<RenderedQuery> rendered = new ArrayList<>(queries.size());
        for (Update query : queries) {
            RenderedQuery next = query.render(dialect);
            if (!next.returnedColumns().isEmpty()) {
                throw new IllegalArgumentException(
                        "Batch updates do not support returned rows");
            }
            rendered.add(next);
        }
        return executeBatch(rendered, "UPDATE batch");
    }

    int delete(Delete query) {
        RenderedQuery rendered = query.render(dialect);
        if (!rendered.returnedColumns().isEmpty()) {
            throw new IllegalArgumentException("Use an explicit RETURNING operation for returned rows");
        }
        return executeUpdate(rendered, "DELETE");
    }

    <T> List<T> deleteReturning(Delete query, RowMapper<T> mapper) {
        RenderedQuery rendered = query.render(dialect);
        if (rendered.returnedColumns().isEmpty()) {
            throw new IllegalArgumentException("Delete does not request returned columns");
        }
        return execute(rendered, "DELETE RETURNING", () -> {
            try (StatementHandle handle = prepare(rendered);
                 ResultSet resultSet = handle.statement().executeQuery()) {
                return mapReturned(resultSet, rendered.returnedColumns(), mapper);
            }
        });
    }

    int insert(Insert query) {
        RenderedQuery rendered = query.render(dialect);
        if (!rendered.returnedColumns().isEmpty() || rendered.requestsGeneratedKey()) {
            throw new IllegalArgumentException("Use an explicit returned-row or generated-key operation");
        }
        return executeUpdate(rendered, "INSERT");
    }

    int[] insertBatch(List<Insert> queries) {
        List<RenderedQuery> rendered = new ArrayList<>(queries.size());
        for (Insert query : queries) {
            RenderedQuery next = query.render(dialect);
            if (!next.returnedColumns().isEmpty() || next.requestsGeneratedKey()) {
                throw new IllegalArgumentException(
                        "Batch inserts do not support returned rows or generated-key retrieval");
            }
            rendered.add(next);
        }
        return executeBatch(rendered, "INSERT batch");
    }

    private int executeUpdate(RenderedQuery rendered, String operation) {
        return execute(rendered, operation, () -> {
            try (StatementHandle handle = prepare(rendered)) {
                return handle.statement().executeUpdate();
            }
        });
    }

    private int[] executeBatch(List<RenderedQuery> rendered, String operation) {
        if (rendered.isEmpty()) {
            return new int[0];
        }
        boolean logging = queryLogger != QueryLogger.none();
        if (logging) {
            for (RenderedQuery query : rendered) {
                queryLogger.log(query.sql(), query.binds());
            }
        }
        long start = logging ? System.nanoTime() : 0;
        Throwable failure = null;
        try {
            return executeBatchQueries(rendered);
        } catch (SQLException exception) {
            DataAccessException wrapped = new DataAccessException(
                    operation + " failed: " + rendered.getFirst().sql(), exception);
            failure = wrapped;
            throw wrapped;
        } catch (RuntimeException | Error exception) {
            failure = exception;
            throw exception;
        } finally {
            if (logging) {
                long elapsed = System.nanoTime() - start;
                Throwable loggerFailure = null;
                for (RenderedQuery query : rendered) {
                    try {
                        queryLogger.completed(
                                new QueryMetrics(query.sql(), query.binds(), elapsed, failure == null));
                    } catch (RuntimeException | Error exception) {
                        if (failure != null && exception != failure) {
                            failure.addSuppressed(exception);
                        } else if (loggerFailure == null) {
                            loggerFailure = exception;
                        } else if (exception != loggerFailure) {
                            loggerFailure.addSuppressed(exception);
                        }
                    }
                }
                if (loggerFailure instanceof RuntimeException runtimeException) {
                    throw runtimeException;
                }
                if (loggerFailure instanceof Error error) {
                    throw error;
                }
            }
        }
    }

    private int[] executeBatchQueries(List<RenderedQuery> rendered) throws SQLException {
        int[] result = new int[rendered.size()];
        int start = 0;
        while (start < rendered.size()) {
            int end = start + 1;
            while (end < rendered.size()
                    && sameBatchStatement(rendered.get(start), rendered.get(end))) {
                end++;
            }
            int[] counts = executeBatchGroup(rendered, start, end);
            System.arraycopy(counts, 0, result, start, counts.length);
            start = end;
        }
        return result;
    }

    private int[] executeBatchGroup(List<RenderedQuery> rendered, int start, int end)
            throws SQLException {
        try (StatementHandle handle = prepare(rendered.get(start))) {
            PreparedStatement statement = handle.statement();
            statement.clearBatch();
            bind(statement, rendered.get(start));
            statement.addBatch();
            for (int index = start + 1; index < end; index++) {
                bind(statement, rendered.get(index));
                statement.addBatch();
            }
            int[] counts = statement.executeBatch();
            int expected = end - start;
            if (counts.length != expected) {
                throw new SQLException(
                        "JDBC batch returned " + counts.length + " counts for " + expected + " operations");
            }
            return counts;
        }
    }

    private static boolean sameBatchStatement(RenderedQuery left, RenderedQuery right) {
        if (!left.sql().equals(right.sql()) || left.binds().size() != right.binds().size()) {
            return false;
        }
        for (int index = 0; index < left.binds().size(); index++) {
            Bind<?> leftBind = left.binds().get(index);
            Bind<?> rightBind = right.binds().get(index);
            if (leftBind.javaType() != rightBind.javaType() || leftBind.sqlType() != rightBind.sqlType()) {
                return false;
            }
        }
        return true;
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

    private StatementHandle prepare(RenderedQuery rendered) throws SQLException {
        return prepare(rendered, false);
    }

    private StatementHandle prepare(RenderedQuery rendered, boolean generatedKeys) throws SQLException {
        PreparedStatement statement = preparedStatement(rendered.sql(), generatedKeys);
        boolean success = false;
        try {
            if (isCached()) {
                statement.clearParameters();
            }
            bind(statement, rendered);
            success = true;
            return new StatementHandle(statement, isCached());
        } finally {
            if (!success && !isCached()) {
                statement.close();
            }
        }
    }

    private void bind(PreparedStatement statement, RenderedQuery rendered) throws SQLException {
        for (int index = 0; index < rendered.binds().size(); index++) {
            Bind<?> bind = rendered.binds().get(index);
            codecs.bind(statement, index + 1, bind.value(), bind.javaType(), bind.sqlType(), dialect);
        }
    }

    private PreparedStatement preparedStatement(String sql, boolean generatedKeys) throws SQLException {
        if (!isCached()) {
            return generatedKeys
                    ? connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)
                    : connection.prepareStatement(sql);
        }
        if (lastStatement != null && lastGeneratedKeys == generatedKeys && lastSql.equals(sql)) {
            return lastStatement;
        }
        LinkedHashMap<String, PreparedStatement> cache = generatedKeys
                ? generatedKeyStatements
                : statements;
        PreparedStatement statement = cache.get(sql);
        if (statement == null) {
            if (cache.size() >= MAX_CACHED_STATEMENTS) {
                Map.Entry<String, PreparedStatement> eldest = cache.entrySet().iterator().next();
                cache.remove(eldest.getKey());
                if (eldest.getValue() == lastStatement) {
                    lastStatement = null;
                    lastSql = null;
                }
                eldest.getValue().close();
            }
            statement = generatedKeys
                    ? connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)
                    : connection.prepareStatement(sql);
            cache.put(sql, statement);
        }
        lastSql = sql;
        lastGeneratedKeys = generatedKeys;
        lastStatement = statement;
        return statement;
    }

    SQLException close() {
        SQLException failure = null;
        if (isCached()) {
            failure = close(statements, failure);
            failure = close(generatedKeyStatements, failure);
            statements.clear();
            generatedKeyStatements.clear();
        }
        lastSql = null;
        lastStatement = null;
        cachedProjections = null;
        cachedPlan = null;
        return failure;
    }

    private static SQLException close(
            LinkedHashMap<String, PreparedStatement> statements, SQLException failure) {
        for (PreparedStatement statement : statements.values()) {
            try {
                statement.close();
            } catch (SQLException exception) {
                if (failure == null) {
                    failure = exception;
                } else {
                    failure.addSuppressed(exception);
                }
            }
        }
        return failure;
    }

    private boolean isCached() {
        return statements != null;
    }

    private static LinkedHashMap<String, PreparedStatement> statementCache() {
        return new LinkedHashMap<>(MAX_CACHED_STATEMENTS, 0.75f, true);
    }

    private record StatementHandle(PreparedStatement statement, boolean cached) implements AutoCloseable {
        @Override
        public void close() throws SQLException {
            if (!cached) {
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
        if (mapper instanceof RecordMapper<?> recordMapper) {
            @SuppressWarnings("unchecked")
            RecordMapper<T> typedMapper = (RecordMapper<T>) recordMapper;
            RecordMapper<T>.Cursor cursor = null;
            while (resultSet.next()) {
                if (plan == null) {
                    plan = plan(resultSet, projections);
                    cursor = typedMapper.cursor(plan);
                }
                results.add(cursor.map(resultSet, rowNumber++));
            }
            return results;
        }
        while (resultSet.next()) {
            if (plan == null) {
                plan = plan(resultSet, projections);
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
        List<dev.drizzql.query.Projection<?>> projections = Row.columnProjections(columns);
        if (mapper instanceof RecordMapper<?> recordMapper) {
            @SuppressWarnings("unchecked")
            RecordMapper<T> typedMapper = (RecordMapper<T>) recordMapper;
            RecordMapper<T>.Cursor cursor = null;
            while (resultSet.next()) {
                if (plan == null) {
                    plan = plan(resultSet, projections);
                    cursor = typedMapper.cursor(plan);
                }
                results.add(cursor.map(resultSet, rowNumber++));
            }
            return results;
        }
        while (resultSet.next()) {
            if (plan == null) {
                plan = plan(resultSet, projections);
            }
            results.add(mapper.map(plan.read(resultSet), rowNumber++));
        }
        return results;
    }

    private Row.Plan plan(
            ResultSet resultSet,
            List<dev.drizzql.query.Projection<?>> projections) throws SQLException {
        if (cachedPlan != null && cachedProjections.equals(projections)) {
            return cachedPlan;
        }
        Row.Plan plan = Row.plan(resultSet, projections, codecs, dialect);
        cachedProjections = projections;
        cachedPlan = plan;
        return plan;
    }
}
