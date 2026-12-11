package dev.drizzql.jdbc;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.reflect.RecordComponent;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

final class RecordMapper<T> implements RowMapper<T> {
    private static final ConcurrentMap<Class<?>, RecordMetadata> METADATA = new ConcurrentHashMap<>();

    private final Class<T> recordClass;
    private final ConcurrentMap<Row.RowShape, RecordBinding> bindings = new ConcurrentHashMap<>();
    private volatile ShapeBinding last;

    RecordMapper(Class<T> recordClass) {
        this.recordClass = Objects.requireNonNull(recordClass, "recordClass");
        if (!recordClass.isRecord()) {
            throw new IllegalArgumentException(recordClass.getTypeName() + " is not a record");
        }
        METADATA.computeIfAbsent(recordClass, RecordMetadata::discover);
    }

    @Override
    @SuppressWarnings("unchecked")
    public T map(Row row, int rowNumber) {
        Row.RowShape rowShape = row.shape();
        ShapeBinding cached = last;
        RecordBinding binding;
        if (cached != null && cached.shape() == rowShape) {
            binding = cached.binding();
        } else {
            binding = bindings.computeIfAbsent(rowShape, shape -> bind(row));
            last = new ShapeBinding(rowShape, binding);
        }
        Object[] arguments = new Object[binding.columnIndexes().length];
        for (int componentIndex = 0; componentIndex < arguments.length; componentIndex++) {
            Object value = row.valueAt(binding.columnIndexes()[componentIndex]);
            Class<?> componentType = binding.componentTypes()[componentIndex];
            if (value == null && componentType.isPrimitive()) {
                throw new MappingException("SQL NULL cannot map to primitive " + componentType.getTypeName()
                        + " component " + binding.componentNames()[componentIndex] + " in row " + rowNumber);
            }
            arguments[componentIndex] = value;
        }
        try {
            return (T) (Object) binding.constructor().invokeExact(arguments);
        } catch (RuntimeException | Error exception) {
            throw exception;
        } catch (Throwable exception) {
            throw new MappingException("Cannot construct " + recordClass.getTypeName()
                    + " for row " + rowNumber, exception);
        }
    }

    private RecordBinding bind(Row row) {
        if (!row.duplicateLabels().isEmpty()) {
            throw new MappingException("Cannot map a record from duplicate result labels: "
                    + row.duplicateLabels());
        }
        RecordMetadata metadata = METADATA.get(recordClass);
        int[] indexes = new int[metadata.components().length];
        for (int componentIndex = 0; componentIndex < metadata.components().length; componentIndex++) {
            RecordComponent component = metadata.components()[componentIndex];
            try {
                indexes[componentIndex] = row.indexOf(component.getName());
            } catch (MappingException exception) {
                throw new MappingException("Missing component column '" + component.getName()
                        + "' for " + recordClass.getTypeName(), exception);
            }
        }
        return new RecordBinding(
                metadata.constructor(),
                metadata.componentTypes(),
                metadata.componentNames(),
                indexes);
    }

    private record ShapeBinding(Row.RowShape shape, RecordBinding binding) {
    }

    private record RecordBinding(
            MethodHandle constructor,
            Class<?>[] componentTypes,
            String[] componentNames,
            int[] columnIndexes) {
    }

    private record RecordMetadata(
            RecordComponent[] components,
            Class<?>[] componentTypes,
            String[] componentNames,
            MethodHandle constructor) {
        private static RecordMetadata discover(Class<?> recordClass) {
            RecordComponent[] components = recordClass.getRecordComponents();
            Class<?>[] componentTypes = Arrays.stream(components)
                    .map(RecordComponent::getType)
                    .toArray(Class<?>[]::new);
            String[] componentNames = Arrays.stream(components)
                    .map(RecordComponent::getName)
                    .toArray(String[]::new);
            try {
                MethodHandles.Lookup lookup = MethodHandles.privateLookupIn(
                        recordClass, MethodHandles.lookup());
                MethodHandle constructor = lookup.findConstructor(
                                recordClass, MethodType.methodType(void.class, componentTypes))
                        .asSpreader(Object[].class, componentTypes.length)
                        .asType(MethodType.methodType(Object.class, Object[].class));
                return new RecordMetadata(components, componentTypes, componentNames, constructor);
            } catch (IllegalAccessException | NoSuchMethodException exception) {
                throw new MappingException("Cannot find canonical record constructor for "
                        + recordClass.getTypeName(), exception);
            }
        }
    }
}
