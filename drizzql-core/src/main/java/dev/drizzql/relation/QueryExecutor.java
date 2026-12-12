package dev.drizzql.relation;

import dev.drizzql.jdbc.RowMapper;
import dev.drizzql.query.Select;
import dev.drizzql.schema.Table;
import dev.drizzql.sql.Dialect;
import java.util.List;

public interface QueryExecutor {
    Dialect dialect();

    <T> List<T> select(Select query, RowMapper<T> mapper);

    default <R> RelationQuery<R> query(Select query, Class<R> rootClass) {
        return new RelationLoader(this).query(query, rootClass);
    }

    default <R> RelationQuery<R> query(Select query, RowMapper<R> rootMapper) {
        return new RelationLoader(this).query(query, rootMapper);
    }

    default <R> RelationQuery<R> query(Table table, Class<R> rootClass) {
        return query(RecordProjection.select(table, rootClass), rootClass);
    }
}
