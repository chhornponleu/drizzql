package dev.drizzql.relation;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.Arrays;

public record RowKey(List<Object> values) {
    public RowKey {
        Objects.requireNonNull(values, "values");
        values = Collections.unmodifiableList(new ArrayList<>(values));
    }

    public static RowKey of(Object... values) {
        return new RowKey(Arrays.asList(values));
    }

    public boolean containsNull() {
        return values.stream().anyMatch(Objects::isNull);
    }

    public int arity() {
        return values.size();
    }
}
