package dev.drizzql.relation;

import dev.drizzql.schema.Column;
import dev.drizzql.schema.Key;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.RecordComponent;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;

final class RecordKeyExtractor {
    private RecordKeyExtractor() {
    }

    static <T> Function<T, RowKey> forColumns(Class<T> recordClass, Key key) {
        if (!recordClass.isRecord()) {
            throw new IllegalArgumentException(recordClass.getTypeName()
                    + " is not a record; supply an explicit RowKey function");
        }
        Map<String, RecordComponent> components = new HashMap<>();
        for (RecordComponent component : recordClass.getRecordComponents()) {
            if (components.putIfAbsent(normalize(component.getName()), component) != null) {
                throw new IllegalArgumentException("Ambiguous record components in " + recordClass.getTypeName()
                        + "; supply an explicit RowKey function");
            }
        }
        List<Method> accessors = new ArrayList<>(key.columns().size());
        for (Column<?> column : key.columns()) {
            RecordComponent component = components.get(normalize(column.name()));
            if (component == null) {
                throw new IllegalArgumentException("Record " + recordClass.getTypeName()
                        + " has no component matching key column " + column.name()
                        + "; supply an explicit RowKey function");
            }
            Method accessor = component.getAccessor();
            if (!accessor.trySetAccessible()) {
                throw new IllegalArgumentException("Cannot access record component "
                        + component.getName() + " on " + recordClass.getTypeName()
                        + "; supply an explicit RowKey function");
            }
            accessors.add(accessor);
        }
        List<Method> immutableAccessors = List.copyOf(accessors);
        return record -> {
            List<Object> values = new ArrayList<>(immutableAccessors.size());
            try {
                for (Method accessor : immutableAccessors) {
                    values.add(accessor.invoke(record));
                }
            } catch (IllegalAccessException | InvocationTargetException exception) {
                throw new IllegalStateException(
                        "Cannot read relationship key from " + recordClass.getTypeName(),
                        exception);
            }
            return new RowKey(values);
        };
    }

    private static String normalize(String identifier) {
        return identifier.replace("_", "").toLowerCase(Locale.ROOT);
    }
}
