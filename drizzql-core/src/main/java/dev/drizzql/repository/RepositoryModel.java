package dev.drizzql.repository;

import dev.drizzql.jdbc.MappingException;
import dev.drizzql.jdbc.Row;
import dev.drizzql.jdbc.RowMapper;
import dev.drizzql.query.Condition;
import dev.drizzql.query.Delete;
import dev.drizzql.query.Insert;
import dev.drizzql.query.InsertRow;
import dev.drizzql.query.Select;
import dev.drizzql.query.Update;
import dev.drizzql.relation.RowKey;
import dev.drizzql.schema.Column;
import dev.drizzql.schema.Key;
import dev.drizzql.schema.Table;
import java.beans.BeanInfo;
import java.beans.IntrospectionException;
import java.beans.Introspector;
import java.beans.PropertyDescriptor;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.reflect.Method;
import java.lang.reflect.RecordComponent;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;

final class RepositoryModel<T> implements RowMapper<T> {
    private static final ClassValue<EntityAccess<?>> ENTITY_ACCESS = new ClassValue<>() {
        @Override
        protected EntityAccess<?> computeValue(Class<?> type) {
            return EntityAccess.discover(type);
        }
    };

    private final RepositoryMapping<T> mapping;
    private final EntityAccess<T> access;
    private final List<Binding> bindings;
    private final Map<Column<?>, Binding> bindingsByColumn;
    private final Set<Column<?>> keyColumns;
    private final Set<Column<?>> generatedColumns;
    private final Set<Column<?>> defaultedColumns;
    private final Key primaryKey;
    private final RowMapper<T> mapper;

    private RepositoryModel(
            RepositoryMapping<T> mapping,
            EntityAccess<T> access,
            List<Binding> bindings,
            Map<Column<?>, Binding> bindingsByColumn,
            Key primaryKey,
            Set<Column<?>> generatedColumns,
            Set<Column<?>> defaultedColumns) {
        this.mapping = mapping;
        this.access = access;
        this.bindings = List.copyOf(bindings);
        this.bindingsByColumn = Collections.unmodifiableMap(bindingsByColumn);
        this.primaryKey = primaryKey;
        this.keyColumns = Set.copyOf(primaryKey.columns());
        this.generatedColumns = Set.copyOf(generatedColumns);
        this.defaultedColumns = Set.copyOf(defaultedColumns);
        this.mapper = this;
    }

    static <T> RepositoryModel<T> create(RepositoryMapping<T> mapping) {
        Objects.requireNonNull(mapping, "mapping");
        @SuppressWarnings("unchecked")
        EntityAccess<T> access = (EntityAccess<T>) ENTITY_ACCESS.get(mapping.entityType());
        Map<String, List<Property>> properties = new HashMap<>();
        for (Property property : access.properties()) {
            properties.computeIfAbsent(property.normalizedName(), ignored -> new ArrayList<>())
                    .add(property);
        }
        Set<String> ignoredProperties = mapping.configuredIgnoredProperties();
        for (String ignored : ignoredProperties) {
            if (!properties.containsKey(ignored)) {
                throw new IllegalArgumentException("Cannot ignore unknown "
                        + mapping.entityType().getTypeName() + " property " + ignored);
            }
        }

        Map<String, Column<?>> configuredColumns = mapping.configuredPropertyColumns();
        List<Binding> bindings = new ArrayList<>(mapping.table().columns().size());
        Map<Column<?>, Binding> byColumn = new IdentityHashMap<>();
        Set<String> usedProperties = new HashSet<>();
        Set<Column<?>> usedColumns = Collections.newSetFromMap(new IdentityHashMap<>());

        for (Column<?> column : mapping.table().columns()) {
            String columnName = normalize(column.name());
            Property property = findProperty(
                    mapping, properties, configuredColumns, columnName, column);
            if (!mapping.entityType().isRecord() && property.writer() == null) {
                throw new IllegalArgumentException(
                        "Mapped JavaBean property " + property.name()
                                + " on " + mapping.entityType().getTypeName()
                                + " requires a setter");
            }
            validateType(mapping.entityType(), property, column);
            usedProperties.add(property.normalizedName());
            if (!usedColumns.add(column)) {
                throw new IllegalStateException("Column " + column.name() + " was mapped twice");
            }
            Binding binding = new Binding(column, property);
            bindings.add(binding);
            byColumn.put(column, binding);
        }

        for (Property property : access.properties()) {
            if (ignoredProperties.contains(property.normalizedName())
                    || usedProperties.contains(property.normalizedName())) {
                continue;
            }
            throw new IllegalArgumentException(
                    "Entity property " + property.name() + " on "
                            + mapping.entityType().getTypeName()
                            + " has no matching column on table "
                            + mapping.table().name() + "; ignore it explicitly or map it");
        }

        Key primaryKey = mapping.configuredPrimaryKey();
        if (primaryKey == null) {
            if (!mapping.table().hasPrimaryKey()) {
                throw new IllegalArgumentException(
                        "Repository table " + mapping.table().name()
                                + " must declare a primary key or map one explicitly");
            }
            primaryKey = mapping.table().primaryKey();
        }
        if (primaryKey.table() != mapping.table()) {
            throw new IllegalArgumentException("Primary key must belong to repository table "
                    + mapping.table().name());
        }
        for (Column<?> column : primaryKey.columns()) {
            if (!byColumn.containsKey(column)) {
                throw new IllegalArgumentException(
                        "Primary key column " + column.name()
                                + " has no mapped " + mapping.entityType().getTypeName() + " property");
            }
        }

        Set<Column<?>> generated = Collections.newSetFromMap(new IdentityHashMap<>());
        Set<Column<?>> defaulted = Collections.newSetFromMap(new IdentityHashMap<>());
        for (Column<?> column : mapping.table().columns()) {
            if (column.generated()) {
                generated.add(column);
            }
            if (column.hasDefault()) {
                defaulted.add(column);
            }
        }
        generated.addAll(mapping.configuredGeneratedColumns());
        defaulted.addAll(mapping.configuredDefaultedColumns());
        for (Column<?> column : generated) {
            if (!byColumn.containsKey(column)) {
                throw new IllegalArgumentException("Generated column " + column.name()
                        + " must be mapped to " + mapping.entityType().getTypeName());
            }
        }
        for (Column<?> column : defaulted) {
            if (!byColumn.containsKey(column)) {
                throw new IllegalArgumentException("Defaulted column " + column.name()
                        + " must be mapped to " + mapping.entityType().getTypeName());
            }
        }

        return new RepositoryModel<>(
                mapping, access, bindings, byColumn, primaryKey, generated, defaulted);
    }

    Class<T> entityClass() {
        return mapping.entityType();
    }

    Table table() {
        return mapping.table();
    }

    Key primaryKey() {
        return primaryKey;
    }

    List<Column<?>> columns() {
        List<Column<?>> columns = new ArrayList<>(bindings.size());
        for (Binding binding : bindings) {
            columns.add(binding.column());
        }
        return List.copyOf(columns);
    }

    Column<?> generatedKeyColumn() {
        List<Column<?>> generatedKeyColumns = primaryKey.columns().stream()
                .filter(generatedColumns::contains)
                .toList();
        if (generatedKeyColumns.size() != 1) {
            throw new IllegalStateException(
                    "Repository table " + mapping.table().name()
                            + " must have exactly one generated primary-key column for generatedKey()");
        }
        return generatedKeyColumns.getFirst();
    }

    boolean isGenerated(Column<?> column) {
        return generatedColumns.contains(Objects.requireNonNull(column, "column"));
    }

    Select select(Select query) {
        Select result = query;
        if (result.projections().isEmpty()) {
            for (Column<?> column : columns()) {
                result = result.select(column);
            }
        }
        return result;
    }

    Select select() {
        return select(Select.from(mapping.table()));
    }

    RowMapper<T> mapper() {
        return mapper;
    }

    Insert insert(T entity) {
        Insert query = Insert.into(mapping.table());
        for (Value value : valuesForInsert(entity)) {
            query = set(query, value.column(), value.value());
        }
        return query;
    }

    Insert includeGenerated(Insert query, T entity, Column<?> column) {
        Objects.requireNonNull(query, "query");
        Objects.requireNonNull(column, "column");
        if (!generatedColumns.contains(column)) {
            throw new IllegalArgumentException("Column " + column.name()
                    + " is not marked generated on table " + mapping.table().name());
        }
        Binding binding = bindingsByColumn.get(column);
        Object value = read(Objects.requireNonNull(entity, "entity"), binding);
        if (value == null) {
            throw new IllegalArgumentException("Generated column " + column.name()
                    + " must have a non-null value when explicitly included");
        }
        requireAssignable(binding, value);
        return set(query, column, value);
    }

    InsertRow insertRow(T entity) {
        InsertRow row = InsertRow.of();
        List<Value> values = valuesForInsert(entity);
        for (Value value : values) {
            row = set(row, value.column(), value.value());
        }
        if (values.isEmpty()) {
            throw new IllegalArgumentException(
                    "Cannot insert " + mapping.entityType().getTypeName()
                            + " because every mapped value is generated or defaulted");
        }
        return row;
    }

    Update update(T entity) {
        Update query = Update.table(mapping.table());
        for (Binding binding : bindings) {
            if (keyColumns.contains(binding.column()) || generatedColumns.contains(binding.column())) {
                continue;
            }
            Object value = read(entity, binding);
            requireAssignable(binding, value);
            query = set(query, binding.column(), value);
        }
        return query.where(keyCondition(entity));
    }

    Delete delete(T entity) {
        return Delete.from(mapping.table()).where(keyCondition(entity));
    }

    Condition keyCondition(T entity) {
        Objects.requireNonNull(entity, "entity");
        Condition result = null;
        for (Column<?> column : primaryKey.columns()) {
            Binding binding = bindingsByColumn.get(column);
            Object value = read(entity, binding);
            if (value == null) {
                throw new IllegalArgumentException("Primary key property for column "
                        + column.name() + " must not be null");
            }
            Condition next = Condition.columnEquals(column, value);
            result = result == null ? next : result.and(next);
        }
        return Objects.requireNonNull(result, "primary key condition");
    }

    Condition keyCondition(Object... values) {
        Object[] keyValues = Objects.requireNonNull(values, "values");
        if (keyValues.length != primaryKey.columns().size()) {
            throw new IllegalArgumentException("Primary key " + mapping.table().name()
                    + " expects " + primaryKey.columns().size()
                    + " values but received " + keyValues.length);
        }
        Condition result = null;
        for (int index = 0; index < keyValues.length; index++) {
            Condition next = Condition.columnEquals(
                    primaryKey.columns().get(index), keyValues[index]);
            result = result == null ? next : result.and(next);
        }
        return Objects.requireNonNull(result, "primary key condition");
    }

    Function<T, RowKey> keyExtractor(Key key) {
        Objects.requireNonNull(key, "key");
        if (key.table() != mapping.table()) {
            throw new IllegalArgumentException("Relationship key must belong to table "
                    + mapping.table().name());
        }
        List<Binding> keyBindings = new ArrayList<>(key.columns().size());
        for (Column<?> column : key.columns()) {
            Binding binding = bindingsByColumn.get(column);
            if (binding == null) {
                throw new IllegalArgumentException("Key column " + column.name()
                        + " is not mapped to " + mapping.entityType().getTypeName());
            }
            keyBindings.add(binding);
        }
        return entity -> {
            List<Object> values = new ArrayList<>(keyBindings.size());
            for (Binding binding : keyBindings) {
                values.add(read(entity, binding));
            }
            return new RowKey(values);
        };
    }

    List<Insert> insertBatch(List<T> entities) {
        return entities.stream().map(this::insert).toList();
    }

    List<Update> updateBatch(List<T> entities) {
        return entities.stream().map(this::update).toList();
    }

    List<T> requireEntities(List<T> entities, String operation) {
        List<T> copied = List.copyOf(Objects.requireNonNull(entities, operation));
        copied.forEach(entity -> Objects.requireNonNull(entity, operation + " entity"));
        return copied;
    }

    @Override
    public T map(Row row, int rowNumber) {
        Objects.requireNonNull(row, "row");
        Object[] values = new Object[access.properties().size()];
        boolean[] bound = new boolean[access.properties().size()];
        Arrays.fill(values, null);
        for (Binding binding : bindings) {
            Object value = row.get(binding.column());
            if (value == null && binding.property().type().isPrimitive()) {
                throw new MappingException("SQL NULL cannot map to primitive "
                        + binding.property().type().getTypeName()
                        + " property " + binding.property().name()
                        + " in row " + rowNumber);
            }
            values[binding.property().index()] = value;
            bound[binding.property().index()] = true;
        }
        return access.construct(values, bound, rowNumber);
    }

    private List<Value> valuesForInsert(T entity) {
        Objects.requireNonNull(entity, "entity");
        List<Value> values = new ArrayList<>(bindings.size());
        for (Binding binding : bindings) {
            Object value = read(entity, binding);
            if (generatedColumns.contains(binding.column())) {
                continue;
            }
            if (defaultedColumns.contains(binding.column()) && value == null) {
                continue;
            }
            requireAssignable(binding, value);
            values.add(new Value(binding.column(), value));
        }
        return values;
    }

    private Object read(T entity, Binding binding) {
        return binding.property().read(entity);
    }

    private void requireAssignable(Binding binding, Object value) {
        Class<?> expected = binding.column().javaType();
        if (value != null && !expected.isInstance(value)) {
            throw new IllegalArgumentException("Property " + binding.property().name()
                    + " value " + value + " is not assignable to "
                    + expected.getTypeName() + " for column " + binding.column().name());
        }
        if (value == null && !binding.column().nullable()) {
            throw new IllegalArgumentException("Property " + binding.property().name()
                    + " for non-null column " + binding.column().name() + " must not be null");
        }
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private static Insert set(Insert insert, Column<?> column, Object value) {
        return insert.set((Column) column, value);
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private static InsertRow set(InsertRow row, Column<?> column, Object value) {
        return row.set((Column) column, value);
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private static Update set(Update update, Column<?> column, Object value) {
        return update.set((Column) column, value);
    }

    private static Property findProperty(
            RepositoryMapping<?> mapping,
            Map<String, List<Property>> properties,
            Map<String, Column<?>> configuredColumns,
            String columnName,
            Column<?> column) {
        String configuredName = configuredColumns.entrySet().stream()
                .filter(entry -> entry.getValue() == column)
                .map(Map.Entry::getKey)
                .findFirst()
                .orElse(columnName);
        List<Property> candidates = properties.get(configuredName);
        if (candidates == null || candidates.isEmpty()) {
            throw new IllegalArgumentException(
                    "No " + mapping.entityType().getTypeName()
                            + " property matches column " + column.name()
                            + " on table " + mapping.table().name());
        }
        List<Property> available = candidates.stream()
                .filter(property -> !mapping.configuredIgnoredProperties()
                        .contains(property.normalizedName()))
                .toList();
        if (available.size() != 1) {
            throw new IllegalArgumentException(
                    "Expected one " + mapping.entityType().getTypeName()
                            + " property matching column " + column.name()
                            + " but found " + available.size());
        }
        return available.getFirst();
    }

    private static void validateType(Class<?> entityClass, Property property, Column<?> column) {
        Class<?> propertyType = box(property.type());
        if (column.javaType() != propertyType) {
            throw new IllegalArgumentException(
                    "Property " + property.name() + " on " + entityClass.getTypeName()
                            + " has type " + property.type().getTypeName()
                            + " but column " + column.name() + " requires "
                            + column.javaType().getTypeName());
        }
    }

    private static String normalize(String value) {
        return value.replace("_", "").toLowerCase(Locale.ROOT);
    }

    private static Class<?> box(Class<?> type) {
        if (!type.isPrimitive()) {
            return type;
        }
        if (type == boolean.class) return Boolean.class;
        if (type == byte.class) return Byte.class;
        if (type == short.class) return Short.class;
        if (type == int.class) return Integer.class;
        if (type == long.class) return Long.class;
        if (type == float.class) return Float.class;
        if (type == double.class) return Double.class;
        if (type == char.class) return Character.class;
        return type;
    }

    private record Binding(Column<?> column, Property property) {
    }

    private record Value(Column<?> column, Object value) {
    }

    private record Property(
            int index,
            String name,
            String normalizedName,
            Class<?> type,
            MethodHandle reader,
            MethodHandle writer) {
        private Object read(Object entity) {
            try {
                return reader.invokeExact(entity);
            } catch (RuntimeException | Error exception) {
                throw exception;
            } catch (Throwable exception) {
                throw new MappingException(
                        "Cannot read property " + name + " from "
                                + entity.getClass().getTypeName(), exception);
            }
        }
    }

    private abstract static class EntityAccess<T> {
        private static <T> EntityAccess<T> discover(Class<T> entityClass) {
            if (entityClass.isRecord()) {
                return new RecordAccess<>(entityClass);
            }
            return new BeanAccess<>(entityClass);
        }

        abstract List<Property> properties();

        abstract T construct(Object[] values, boolean[] bound, int rowNumber);
    }

    private static final class RecordAccess<T> extends EntityAccess<T> {
        private final Class<T> recordClass;
        private final List<Property> properties;
        private final MethodHandle constructor;

        private RecordAccess(Class<T> recordClass) {
            this.recordClass = recordClass;
            RecordComponent[] components = recordClass.getRecordComponents();
            Class<?>[] types = Arrays.stream(components)
                    .map(RecordComponent::getType)
                    .toArray(Class<?>[]::new);
            try {
                MethodHandles.Lookup lookup = MethodHandles.privateLookupIn(
                        recordClass, MethodHandles.lookup());
                MethodHandle canonical = lookup.findConstructor(
                                recordClass, MethodType.methodType(void.class, types))
                        .asSpreader(Object[].class, components.length)
                        .asType(MethodType.methodType(Object.class, Object[].class));
                List<Property> next = new ArrayList<>(components.length);
                for (int index = 0; index < components.length; index++) {
                    RecordComponent component = components[index];
                    MethodHandle reader = lookup.unreflect(component.getAccessor())
                            .asType(MethodType.methodType(Object.class, Object.class));
                    next.add(new Property(
                            index,
                            component.getName(),
                            normalize(component.getName()),
                            component.getType(),
                            reader,
                            null));
                }
                this.properties = List.copyOf(next);
                this.constructor = canonical;
            } catch (IllegalAccessException | NoSuchMethodException exception) {
                throw new MappingException("Cannot access record " + recordClass.getTypeName(), exception);
            }
        }

        @Override
        List<Property> properties() {
            return properties;
        }

        @Override
        @SuppressWarnings("unchecked")
        T construct(Object[] values, boolean[] bound, int rowNumber) {
            try {
                for (Property property : properties) {
                    if (!bound[property.index()] && property.type().isPrimitive()) {
                        values[property.index()] = primitiveDefault(property.type());
                    }
                }
                return (T) constructor.invokeExact(values);
            } catch (RuntimeException | Error exception) {
                throw exception;
            } catch (Throwable exception) {
                throw new MappingException("Cannot construct " + recordClass.getTypeName()
                        + " for row " + rowNumber, exception);
            }
        }
    }

    private static final class BeanAccess<T> extends EntityAccess<T> {
        private final Class<T> beanClass;
        private final List<Property> properties;
        private final MethodHandle constructor;

        private BeanAccess(Class<T> beanClass) {
            this.beanClass = beanClass;
            try {
                BeanInfo info = Introspector.getBeanInfo(beanClass, Object.class);
                List<PropertyDescriptor> descriptors = Arrays.stream(info.getPropertyDescriptors())
                        .sorted((left, right) -> left.getName().compareTo(right.getName()))
                        .toList();
                if (descriptors.isEmpty()) {
                    throw new IllegalArgumentException(beanClass.getTypeName()
                            + " does not declare any JavaBean properties");
                }
                MethodHandles.Lookup lookup = MethodHandles.privateLookupIn(
                        beanClass, MethodHandles.lookup());
                var beanConstructor = beanClass.getDeclaredConstructor();
                beanConstructor.trySetAccessible();
                MethodHandle noArg = lookup.unreflectConstructor(beanConstructor)
                        .asType(MethodType.methodType(Object.class));
                List<Property> next = new ArrayList<>(descriptors.size());
                int index = 0;
                for (PropertyDescriptor descriptor : descriptors) {
                    Method readerMethod = descriptor.getReadMethod();
                    if (readerMethod == null) {
                        throw new IllegalArgumentException("JavaBean property "
                                + descriptor.getName() + " on " + beanClass.getTypeName()
                                + " must have a readable getter");
                    }
                    Method writerMethod = descriptor.getWriteMethod();
                    readerMethod.trySetAccessible();
                    if (writerMethod != null) {
                        writerMethod.trySetAccessible();
                    }
                    MethodHandle reader = lookup.unreflect(readerMethod)
                            .asType(MethodType.methodType(Object.class, Object.class));
                    MethodHandle writer = writerMethod == null ? null
                            : lookup.unreflect(writerMethod)
                                    .asType(MethodType.methodType(
                                            void.class, Object.class, Object.class));
                    next.add(new Property(
                            index++,
                            descriptor.getName(),
                            normalize(descriptor.getName()),
                            descriptor.getPropertyType(),
                            reader,
                            writer));
                }
                this.properties = List.copyOf(next);
                this.constructor = noArg;
            } catch (IntrospectionException | NoSuchMethodException | IllegalAccessException exception) {
                throw new MappingException("Cannot access JavaBean " + beanClass.getTypeName()
                        + "; it requires a no-argument constructor and bean accessors", exception);
            }
        }

        @Override
        List<Property> properties() {
            return properties;
        }

        @Override
        @SuppressWarnings("unchecked")
        T construct(Object[] values, boolean[] bound, int rowNumber) {
            try {
                T instance = (T) constructor.invokeExact();
                for (Property property : properties) {
                    if (!bound[property.index()]) {
                        continue;
                    }
                    if (property.writer() == null) {
                        throw new MappingException("JavaBean property " + property.name()
                                + " on " + beanClass.getTypeName() + " has no setter");
                    }
                    Object value = values[property.index()];
                    if (value == null && property.type().isPrimitive()) {
                        throw new MappingException("SQL NULL cannot map to primitive "
                                + property.type().getTypeName() + " property "
                                + property.name() + " in row " + rowNumber);
                    }
                    property.writer().invokeExact(instance, value);
                }
                return instance;
            } catch (RuntimeException | Error exception) {
                throw exception;
            } catch (Throwable exception) {
                throw new MappingException("Cannot construct " + beanClass.getTypeName()
                        + " for row " + rowNumber, exception);
            }
        }
    }

    private static Object primitiveDefault(Class<?> type) {
        if (type == boolean.class) return false;
        if (type == byte.class) return (byte) 0;
        if (type == short.class) return (short) 0;
        if (type == int.class) return 0;
        if (type == long.class) return 0L;
        if (type == float.class) return 0.0f;
        if (type == double.class) return 0.0d;
        if (type == char.class) return '\0';
        throw new IllegalArgumentException("Not a primitive type: " + type.getTypeName());
    }
}
