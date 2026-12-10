package dev.drizzql.jdbc;

@FunctionalInterface
public interface TransactionBody<T> {
    T inTransaction(Transaction transaction) throws Exception;
}
