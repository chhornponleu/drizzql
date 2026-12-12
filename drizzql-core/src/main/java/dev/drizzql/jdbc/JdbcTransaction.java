package dev.drizzql.jdbc;

import dev.drizzql.query.Delete;
import dev.drizzql.query.Insert;
import dev.drizzql.query.Select;
import dev.drizzql.query.Update;
import dev.drizzql.schema.Column;
import dev.drizzql.sql.Dialect;
import java.sql.Connection;
import java.sql.SQLFeatureNotSupportedException;
import java.sql.SQLException;
import java.sql.Savepoint;
import java.util.List;
import java.util.Objects;

final class JdbcTransaction implements Transaction {
    private final Connection connection;
    private final JdbcOperations operations;
    private boolean active = true;

    JdbcTransaction(Connection connection, Dialect dialect, CodecRegistry codecs, QueryLogger queryLogger) {
        this.connection = Objects.requireNonNull(connection, "connection");
        this.operations = new JdbcOperations(connection, dialect, codecs, queryLogger, true);
    }

    @Override
    public <T> List<T> select(Select query, RowMapper<T> mapper) {
        requireActive();
        return operations.select(query, mapper);
    }

    @Override
    public <T> List<T> insertReturning(Insert query, RowMapper<T> mapper) {
        requireActive();
        return operations.insertReturning(query, mapper);
    }

    @Override
    public <K> K insertGeneratedKey(Insert query, Column<K> keyColumn) {
        requireActive();
        return operations.insertGeneratedKey(query, keyColumn);
    }

    @Override
    public int update(Update query) {
        requireActive();
        return operations.update(query);
    }

    @Override
    public <T> List<T> updateReturning(Update query, RowMapper<T> mapper) {
        requireActive();
        return operations.updateReturning(query, mapper);
    }

    @Override
    public int[] updateBatch(List<Update> queries) {
        requireActive();
        return operations.updateBatch(List.copyOf(queries));
    }

    @Override
    public int delete(Delete query) {
        requireActive();
        return operations.delete(query);
    }

    @Override
    public <T> List<T> deleteReturning(Delete query, RowMapper<T> mapper) {
        requireActive();
        return operations.deleteReturning(query, mapper);
    }

    @Override
    public int insert(Insert query) {
        requireActive();
        return operations.insert(query);
    }

    @Override
    public int[] insertBatch(List<Insert> queries) {
        requireActive();
        return operations.insertBatch(List.copyOf(queries));
    }

    @Override
    public <T> T transaction(TransactionBody<T> body) {
        requireActive();
        Objects.requireNonNull(body, "body");
        Savepoint savepoint;
        try {
            if (!connection.getMetaData().supportsSavepoints()) {
                throw new UnsupportedOperationException("The JDBC driver does not support savepoints");
            }
            savepoint = connection.setSavepoint();
        } catch (SQLFeatureNotSupportedException exception) {
            throw new UnsupportedOperationException("The JDBC driver does not support savepoints", exception);
        } catch (SQLException exception) {
            throw new DataAccessException("Cannot create nested transaction savepoint", exception);
        }

        JdbcTransaction nested = new JdbcTransaction(
                connection, operations.dialect(), operations.codecs(), operations.queryLogger());
        Throwable failure = null;
        try {
            T result = body.inTransaction(nested);
            nested.requireActive();
            connection.releaseSavepoint(savepoint);
            return result;
        } catch (Throwable throwable) {
            failure = throwable;
            try {
                connection.rollback(savepoint);
                connection.releaseSavepoint(savepoint);
            } catch (SQLException rollbackFailure) {
                throwable.addSuppressed(rollbackFailure);
            }
            return DrizzqlFailure.rethrow(throwable);
        } finally {
            SQLException closeFailure = nested.close();
            if (closeFailure != null) {
                if (failure == null) {
                    throw new DataAccessException("Cannot close transaction statements", closeFailure);
                }
                failure.addSuppressed(closeFailure);
            }
        }
    }

    @Override
    public Dialect dialect() {
        return operations.dialect();
    }

    CodecRegistry codecs() {
        return operations.codecs();
    }

    void requireActive() {
        if (!active) {
            throw new IllegalStateException("The transaction callback has ended");
        }
    }

    SQLException close() {
        active = false;
        return operations.close();
    }
}
