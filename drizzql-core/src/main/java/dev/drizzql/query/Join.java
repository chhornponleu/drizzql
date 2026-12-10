package dev.drizzql.query;

import dev.drizzql.schema.Table;
import java.util.Objects;

public record Join(Type type, Table table, Condition on) {
    public Join {
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(table, "table");
        Objects.requireNonNull(on, "on");
    }

    public enum Type {
        INNER("INNER JOIN"),
        LEFT("LEFT JOIN"),
        RIGHT("RIGHT JOIN"),
        FULL("FULL JOIN");

        private final String sql;

        Type(String sql) {
            this.sql = sql;
        }

        String sql() {
            return sql;
        }
    }
}
