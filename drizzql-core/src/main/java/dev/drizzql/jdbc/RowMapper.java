package dev.drizzql.jdbc;

import java.sql.SQLException;

@FunctionalInterface
public interface RowMapper<T> {
    T map(Row row, int rowNumber) throws SQLException;
}
