package dev.drizzql.jdbc;

import java.sql.Connection;
import java.sql.SQLException;

public interface ConnectionManager {
    Connection acquire() throws SQLException;

    void release(Connection connection) throws SQLException;
}
