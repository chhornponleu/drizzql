package dev.drizzql.relation;

import dev.drizzql.query.Select;
import dev.drizzql.schema.Column;
import dev.drizzql.schema.Table;
import java.lang.reflect.RecordComponent;
import java.util.List;
import java.util.HashSet;
import java.util.Locale;
import java.util.Objects;

final class RecordProjection {
    private RecordProjection() {
    }

    static Select select(Table table, Class<?> recordClass) {
        Objects.requireNonNull(table, "table");
        Objects.requireNonNull(recordClass, "recordClass");
        if (!recordClass.isRecord()) {
            throw new IllegalArgumentException(recordClass.getTypeName() + " is not a record");
        }
        Select query = Select.from(table);
        var componentNames = new HashSet<String>();
        for (RecordComponent component : recordClass.getRecordComponents()) {
            if (!componentNames.add(normalize(component.getName()))) {
                throw new IllegalArgumentException("Ambiguous record components in " + recordClass.getTypeName()
                        + "; supply an explicit projection");
            }
            List<Column<?>> matches = table.columns().stream()
                    .filter(column -> normalize(column.name()).equals(normalize(component.getName())))
                    .toList();
            if (matches.size() != 1) {
                throw new IllegalArgumentException("Expected one column matching component "
                        + component.getName() + " of " + recordClass.getTypeName()
                        + " on " + table.name() + ", found " + matches.size()
                        + "; supply an explicit projection");
            }
            query = query.select(matches.getFirst().as(component.getName()));
        }
        return query;
    }

    private static String normalize(String name) {
        return name.replace("_", "").toLowerCase(Locale.ROOT);
    }
}
