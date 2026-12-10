package dev.drizzql.jdbc;

import dev.drizzql.query.Delete;
import dev.drizzql.query.Insert;
import dev.drizzql.query.Select;
import dev.drizzql.query.Update;
import dev.drizzql.schema.Column;
import dev.drizzql.relation.QueryExecutor;
import java.util.List;

public interface Transaction extends QueryExecutor {
    <T> List<T> select(Select query, RowMapper<T> mapper);

    <T> List<T> insertReturning(Insert query, RowMapper<T> mapper);

    <K> K insertGeneratedKey(Insert query, Column<K> keyColumn);

    int update(Update query);

    int delete(Delete query);

    int insert(Insert query);

    <T> T transaction(TransactionBody<T> body);
}
