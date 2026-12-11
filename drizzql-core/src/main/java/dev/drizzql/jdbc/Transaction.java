package dev.drizzql.jdbc;

import dev.drizzql.query.Delete;
import dev.drizzql.query.Insert;
import dev.drizzql.query.Select;
import dev.drizzql.query.Update;
import dev.drizzql.schema.Column;
import dev.drizzql.schema.Table;
import dev.drizzql.relation.QueryExecutor;
import java.util.List;

public interface Transaction extends QueryExecutor {
    <T> List<T> select(Select query, RowMapper<T> mapper);

    default <T> List<T> select(Select query, Class<T> rowClass) {
        return select(query, Records.mapper(rowClass));
    }

    default TableSelect select(Table table) {
        return new TableSelect(table, this::select);
    }

    <T> List<T> insertReturning(Insert query, RowMapper<T> mapper);

    default <T> List<T> insertReturning(Insert query, Class<T> rowClass) {
        return insertReturning(query, Records.mapper(rowClass));
    }

    default <K> K insertReturning(Insert query, Column<K> returnedColumn) {
        List<K> rows = insertReturning(query, (row, rowNumber) -> row.get(returnedColumn));
        if (rows.size() != 1) {
            throw new DataAccessException("Expected one returned row but received " + rows.size());
        }
        return rows.getFirst();
    }

    <K> K insertGeneratedKey(Insert query, Column<K> keyColumn);

    int update(Update query);

    default TableUpdate update(Table table) {
        return new TableUpdate(table, this::update);
    }

    int delete(Delete query);

    default TableDelete delete(Table table) {
        return new TableDelete(table, this::delete);
    }

    int insert(Insert query);

    <T> T transaction(TransactionBody<T> body);
}
