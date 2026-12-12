package dev.drizzql.repository;

import dev.drizzql.jdbc.Drizzql;
import dev.drizzql.jdbc.RowMapper;
import dev.drizzql.jdbc.Transaction;
import dev.drizzql.query.Delete;
import dev.drizzql.query.Insert;
import dev.drizzql.query.Select;
import dev.drizzql.query.Update;
import dev.drizzql.relation.QueryExecutor;
import dev.drizzql.schema.Column;
import dev.drizzql.sql.Dialect;
import java.util.List;

interface RepositoryExecutor extends QueryExecutor {
    int insert(Insert query);

    <T> List<T> insertReturning(Insert query, RowMapper<T> mapper);

    <K> K insertGeneratedKey(Insert query, Column<K> column);

    int[] insertBatch(List<Insert> queries);

    int update(Update query);

    <T> List<T> updateReturning(Update query, RowMapper<T> mapper);

    int[] updateBatch(List<Update> queries);

    int delete(Delete query);

    <T> List<T> deleteReturning(Delete query, RowMapper<T> mapper);

    static RepositoryExecutor topLevel(Drizzql db) {
        return new DrizzqlExecutor(db);
    }

    static RepositoryExecutor transaction(Transaction transaction) {
        return new TransactionExecutor(transaction);
    }

    final class DrizzqlExecutor implements RepositoryExecutor {
        private final Drizzql db;

        private DrizzqlExecutor(Drizzql db) {
            this.db = java.util.Objects.requireNonNull(db, "db");
        }

        @Override
        public Dialect dialect() {
            return db.dialect();
        }

        @Override
        public <T> List<T> select(Select query, RowMapper<T> mapper) {
            return db.select(query, mapper);
        }

        @Override
        public int insert(Insert query) {
            return db.insert(query);
        }

        @Override
        public <T> List<T> insertReturning(Insert query, RowMapper<T> mapper) {
            return db.insertReturning(query, mapper);
        }

        @Override
        public <K> K insertGeneratedKey(Insert query, Column<K> column) {
            return db.insertGeneratedKey(query, column);
        }

        @Override
        public int[] insertBatch(List<Insert> queries) {
            return db.insertBatch(queries);
        }

        @Override
        public int update(Update query) {
            return db.update(query);
        }

        @Override
        public <T> List<T> updateReturning(Update query, RowMapper<T> mapper) {
            return db.updateReturning(query, mapper);
        }

        @Override
        public int[] updateBatch(List<Update> queries) {
            return db.updateBatch(queries);
        }

        @Override
        public int delete(Delete query) {
            return db.delete(query);
        }

        @Override
        public <T> List<T> deleteReturning(Delete query, RowMapper<T> mapper) {
            return db.deleteReturning(query, mapper);
        }
    }

    final class TransactionExecutor implements RepositoryExecutor {
        private final Transaction transaction;

        private TransactionExecutor(Transaction transaction) {
            this.transaction = java.util.Objects.requireNonNull(transaction, "transaction");
        }

        @Override
        public Dialect dialect() {
            return transaction.dialect();
        }

        @Override
        public <T> List<T> select(Select query, RowMapper<T> mapper) {
            return transaction.select(query, mapper);
        }

        @Override
        public int insert(Insert query) {
            return transaction.insert(query);
        }

        @Override
        public <T> List<T> insertReturning(Insert query, RowMapper<T> mapper) {
            return transaction.insertReturning(query, mapper);
        }

        @Override
        public <K> K insertGeneratedKey(Insert query, Column<K> column) {
            return transaction.insertGeneratedKey(query, column);
        }

        @Override
        public int[] insertBatch(List<Insert> queries) {
            return transaction.insertBatch(queries);
        }

        @Override
        public int update(Update query) {
            return transaction.update(query);
        }

        @Override
        public <T> List<T> updateReturning(Update query, RowMapper<T> mapper) {
            return transaction.updateReturning(query, mapper);
        }

        @Override
        public int[] updateBatch(List<Update> queries) {
            return transaction.updateBatch(queries);
        }

        @Override
        public int delete(Delete query) {
            return transaction.delete(query);
        }

        @Override
        public <T> List<T> deleteReturning(Delete query, RowMapper<T> mapper) {
            return transaction.deleteReturning(query, mapper);
        }
    }
}
