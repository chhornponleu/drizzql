package dev.drizzql.jdbc;

import dev.drizzql.schema.SqlType;
import dev.drizzql.sql.Dialect;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;

public interface JdbcCodec<T> {
    boolean supports(Class<?> javaType, SqlType sqlType, Dialect dialect);

    void bind(PreparedStatement statement, int parameterIndex, T value, SqlType sqlType, Dialect dialect)
            throws SQLException;

    T read(ResultSet resultSet, int columnIndex, Class<T> javaType, SqlType sqlType, Dialect dialect)
            throws SQLException;
}
