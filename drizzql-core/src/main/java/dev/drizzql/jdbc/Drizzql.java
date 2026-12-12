package dev.drizzql.jdbc;

import dev.drizzql.query.Delete;
import dev.drizzql.query.Insert;
import dev.drizzql.query.RenderedQuery;
import dev.drizzql.query.Select;
import dev.drizzql.query.Update;
import dev.drizzql.relation.QueryExecutor;
import dev.drizzql.schema.Column;
import dev.drizzql.sql.Dialect;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import javax.sql.DataSource;

public class Drizzql implements QueryExecutor {
    private final ConnectionManager connections;
    private final Dialect dialect;
    private final CodecRegistry codecs;
    private final QueryLogger queryLogger;

    public Drizzql(DataSource dataSource, Dialect dialect) {
        this(new DataSourceConnectionManager(dataSource), dialect, CodecRegistry.defaults());
    }

    public Drizzql(DataSource dataSource, Dialect dialect, QueryLogger queryLogger) {
        this(new DataSourceConnectionManager(dataSource), dialect, CodecRegistry.defaults(), queryLogger);
    }

    public Drizzql(ConnectionManager connections, Dialect dialect) {
        this(connections, dialect, CodecRegistry.defaults());
    }

    public Drizzql(ConnectionManager connections, Dialect dialect, CodecRegistry codecs) {
        this(connections, dialect, codecs, QueryLogger.none());
    }

    public Drizzql(ConnectionManager connections, Dialect dialect, CodecRegistry codecs, QueryLogger queryLogger) {
        this.connections = Objects.requireNonNull(connections, "connections");
        this.dialect = Objects.requireNonNull(dialect, "dialect");
        this.codecs = Objects.requireNonNull(codecs, "codecs");
        this.queryLogger = Objects.requireNonNull(queryLogger, "queryLogger");
    }

    protected ConnectionManager connections() {
        return connections;
    }

    public Dialect dialect() {
        return dialect;
    }

    public CodecRegistry codecs() {
        return codecs;
    }

    public <T> List<T> select(Select query, RowMapper<T> mapper) {
        return withConnection(operations -> operations.select(query, mapper));
    }

    public <T> List<T> select(Select query, Class<T> rowClass) {
        return select(query, Records.mapper(rowClass));
    }

    public <T> List<T> insertReturning(Insert query, RowMapper<T> mapper) {
        return withConnection(operations -> operations.insertReturning(query, mapper));
    }

    public <T> List<T> insertReturning(Insert query, Class<T> rowClass) {
        return insertReturning(query, Records.mapper(rowClass));
    }

    public <K> K insertReturning(Insert query, Column<K> returnedColumn) {
        List<K> rows = insertReturning(query, (row, rowNumber) -> row.get(returnedColumn));
        if (rows.size() != 1) {
            throw new DataAccessException("Expected one returned row but received " + rows.size());
        }
        return rows.getFirst();
    }

    public <K> K insertGeneratedKey(Insert query, Column<K> keyColumn) {
        return withConnection(operations -> operations.insertGeneratedKey(query, keyColumn));
    }

    public int update(Update query) {
        return withConnection(operations -> operations.update(query));
    }

    public <T> List<T> updateReturning(Update query, RowMapper<T> mapper) {
        return withConnection(operations -> operations.updateReturning(query, mapper));
    }

    public <T> List<T> updateReturning(Update query, Class<T> rowClass) {
        return updateReturning(query, Records.mapper(rowClass));
    }

    public int[] updateBatch(List<Update> queries) {
        List<Update> batch = List.copyOf(Objects.requireNonNull(queries, "queries"));
        if (batch.isEmpty()) {
            return new int[0];
        }
        return withConnection(operations -> operations.updateBatch(batch));
    }

    public int[] updateBatch(Update... queries) {
        return updateBatch(Arrays.asList(Objects.requireNonNull(queries, "queries")));
    }

    public int delete(Delete query) {
        return withConnection(operations -> operations.delete(query));
    }

    public <T> List<T> deleteReturning(Delete query, RowMapper<T> mapper) {
        return withConnection(operations -> operations.deleteReturning(query, mapper));
    }

    public <T> List<T> deleteReturning(Delete query, Class<T> rowClass) {
        return deleteReturning(query, Records.mapper(rowClass));
    }

    public int insert(Insert query) {
        return withConnection(operations -> operations.insert(query));
    }

    public int[] insertBatch(List<Insert> queries) {
        List<Insert> batch = List.copyOf(Objects.requireNonNull(queries, "queries"));
        if (batch.isEmpty()) {
            return new int[0];
        }
        return withConnection(operations -> operations.insertBatch(batch));
    }

    public int[] insertBatch(Insert... queries) {
        return insertBatch(Arrays.asList(Objects.requireNonNull(queries, "queries")));
    }

    public <T> T transaction(TransactionBody<T> body) {
        Objects.requireNonNull(body, "body");
        Connection connection = acquire();
        boolean priorAutoCommit;
        try {
            priorAutoCommit = connection.getAutoCommit();
            if (priorAutoCommit) {
                connection.setAutoCommit(false);
            }

        } catch (SQLException exception) {
            release(connection, exception);
            throw new DataAccessException("Cannot begin transaction", exception);
        }

        JdbcTransaction transaction = new JdbcTransaction(connection, dialect, codecs, queryLogger);
        Throwable failure = null;
        T result = null;
        try {
            result = body.inTransaction(transaction);
            transaction.requireActive();
            connection.commit();
            return result;
        } catch (Throwable throwable) {
            failure = throwable;
            rollback(connection, throwable);
            return throwFailure(throwable);
        } finally {
            SQLException transactionCloseFailure = transaction.close();
            DataAccessException cleanupFailure = null;
            if (transactionCloseFailure != null) {
                cleanupFailure = new DataAccessException(
                        "Cannot close transaction statements", transactionCloseFailure);
            }
            try {
                if (priorAutoCommit) {
                    connection.setAutoCommit(true);
                }
            } catch (SQLException restoreFailure) {
                if (failure == null) {
                    DataAccessException restoreException =
                            new DataAccessException("Cannot restore connection state", restoreFailure);
                    if (cleanupFailure == null) {
                        cleanupFailure = restoreException;
                    } else {
                        cleanupFailure.addSuppressed(restoreException);
                    }
                } else {
                    failure.addSuppressed(restoreFailure);
                }
            }
            try {
                connections.release(connection);
            } catch (SQLException releaseFailure) {
                if (failure == null) {
                    DataAccessException releaseException =
                            new DataAccessException("Cannot release connection", releaseFailure);
                    if (cleanupFailure == null) {
                        cleanupFailure = releaseException;
                    } else {
                        cleanupFailure.addSuppressed(releaseException);
                    }
                } else {
                    failure.addSuppressed(releaseFailure);
                }
            }
            if (cleanupFailure != null && failure == null) {
                throw cleanupFailure;
            }
            if (cleanupFailure != null) {
                failure.addSuppressed(cleanupFailure);
            }
        }
    }

    protected final <T> T inExistingTransaction(Connection connection, TransactionBody<T> body) {
        Objects.requireNonNull(connection, "connection");
        Objects.requireNonNull(body, "body");
        JdbcTransaction transaction = new JdbcTransaction(connection, dialect, codecs, queryLogger);
        Throwable failure = null;
        try {
            return body.inTransaction(transaction);
        } catch (Throwable throwable) {
            failure = throwable;
            return throwFailure(throwable);
        } finally {
            SQLException closeFailure = transaction.close();
            if (closeFailure != null) {
                if (failure == null) {
                    throw new DataAccessException("Cannot close transaction statements", closeFailure);
                }
                failure.addSuppressed(closeFailure);
            }
        }
    }

    private <T> T withConnection(ConnectionBody<T> body) {
        Connection connection = acquire();
        Throwable failure = null;
        try {
            return body.apply(new JdbcOperations(connection, dialect, codecs, queryLogger));
        } catch (Throwable throwable) {
            failure = throwable;
            return throwFailure(throwable);
        } finally {
            try {
                connections.release(connection);
            } catch (SQLException exception) {
                if (failure == null) {
                    throw new DataAccessException("Cannot release connection", exception);
                }
                failure.addSuppressed(exception);
            }
        }
    }

    private Connection acquire() {
        try {
            return connections.acquire();
        } catch (SQLException exception) {
            throw new DataAccessException("Cannot acquire a JDBC connection", exception);
        }
    }

    private static void rollback(Connection connection, Throwable original) {
        try {
            connection.rollback();
        } catch (SQLException rollbackFailure) {
            original.addSuppressed(rollbackFailure);
        }
    }

    private void release(Connection connection, Throwable original) {
        try {
            connections.release(connection);
        } catch (SQLException releaseFailure) {
            original.addSuppressed(releaseFailure);
        }
    }

    protected static <T> T throwFailure(Throwable throwable) {
        if (throwable instanceof Error error) {
            throw error;
        }
        if (throwable instanceof RuntimeException runtimeException) {
            throw runtimeException;
        }
        throw new DataAccessException("Transaction or database operation failed", throwable);
    }

    @FunctionalInterface
    private interface ConnectionBody<T> {
        T apply(JdbcOperations operations);
    }
}
