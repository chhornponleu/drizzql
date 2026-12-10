package dev.drizzql.relation;

import dev.drizzql.jdbc.RowMapper;
import dev.drizzql.query.Select;
import dev.drizzql.sql.Dialect;
import java.util.List;

public interface QueryExecutor {
    Dialect dialect();

    <T> List<T> select(Select query, RowMapper<T> mapper);
}
