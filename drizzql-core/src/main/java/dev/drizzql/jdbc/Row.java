package dev.drizzql.jdbc;

import dev.drizzql.query.Expression;
import dev.drizzql.query.Projection;
import dev.drizzql.schema.Column;
import dev.drizzql.schema.SqlType;
import dev.drizzql.sql.Dialect;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

public final class Row {
    private final List<String> labels;
    private final List<Object> values;
    private final List<SqlType> sqlTypes;
    private final List<Class<?>> javaTypes;
    private final Map<Expression<?>, Integer> identityIndexes;
    private final Map<String, Integer> labelIndexes;
    private final Set<String> duplicateLabels;
    private final RowShape shape;

    private Row(
            List<String> labels,
            List<Object> values,
            List<SqlType> sqlTypes,
            List<Class<?>> javaTypes,
            Map<Expression<?>, Integer> identityIndexes,
            Map<String, Integer> labelIndexes,
            Set<String> duplicateLabels,
            RowShape shape) {
        this.labels = labels;
        this.values = values;
        this.sqlTypes = sqlTypes;
        this.javaTypes = javaTypes;
        this.identityIndexes = identityIndexes;
        this.labelIndexes = labelIndexes;
        this.duplicateLabels = duplicateLabels;
        this.shape = shape;
    }

    static Row read(
            ResultSet resultSet,
            List<Projection<?>> projections,
            CodecRegistry codecs,
            Dialect dialect) throws SQLException {
        ResultSetMetaData metadata = resultSet.getMetaData();
        int count = metadata.getColumnCount();
        if (count != projections.size()) {
            throw new MappingException("Projected " + projections.size() + " expressions but received "
                    + count + " result columns");
        }
        List<String> labels = new ArrayList<>(count);
        List<Object> values = new ArrayList<>(count);
        List<SqlType> sqlTypes = new ArrayList<>(count);
        List<Class<?>> javaTypes = new ArrayList<>(count);
        Map<Expression<?>, Integer> identityIndexes = new IdentityHashMap<>();
        Map<String, Integer> labelIndexes = new HashMap<>();
        Set<String> duplicateLabels = new HashSet<>();
        List<RowShape.Column> shapeColumns = new ArrayList<>(count);

        for (int index = 0; index < count; index++) {
            Projection<?> projection = projections.get(index);
            Expression<?> expression = projection.expression();
            String label = metadata.getColumnLabel(index + 1);
            Class<?> javaType = expression.javaType();
            SqlType sqlType = expression instanceof Column<?> column
                    ? column.sqlType()
                    : SqlType.infer(javaType);
            Object value = codecs.read(resultSet, index + 1, rawClass(javaType), sqlType, dialect);
            labels.add(label);
            values.add(value);
            sqlTypes.add(sqlType);
            javaTypes.add(javaType);
            identityIndexes.putIfAbsent(expression, index);
            if (labelIndexes.putIfAbsent(label, index) != null) {
                duplicateLabels.add(label);
            }
            shapeColumns.add(new RowShape.Column(label, javaType, sqlType));
        }
        RowShape shape = new RowShape(dialect.id(), codecs.configurationId(), List.copyOf(shapeColumns));
        return new Row(
                List.copyOf(labels),
                Collections.unmodifiableList(new ArrayList<>(values)),
                List.copyOf(sqlTypes),
                List.copyOf(javaTypes),
                identityIndexes,
                Map.copyOf(labelIndexes),
                Set.copyOf(duplicateLabels),
                shape);
    }

    static Row readColumns(
            ResultSet resultSet,
            List<Column<?>> columns,
            CodecRegistry codecs,
            Dialect dialect) throws SQLException {
        List<Projection<?>> projections = new ArrayList<>(columns.size());
        for (Column<?> column : columns) {
            projections.add(new Projection<>(column, null));
        }
        return read(resultSet, projections, codecs, dialect);
    }

    @SuppressWarnings("unchecked")
    public <T> T get(Expression<T> expression) {
        Integer index = identityIndexes.get(Objects.requireNonNull(expression, "expression"));
        if (index == null) {
            throw new MappingException("Expression is not part of this row: " + expression);
        }
        return (T) values.get(index);
    }

    @SuppressWarnings("unchecked")
    public <T> T get(String label, Class<T> javaType) {
        int index = indexOf(Objects.requireNonNull(label, "label"));
        Class<?> actual = javaTypes.get(index);
        if (actual != javaType) {
            throw new MappingException("Column " + label + " maps to " + actual.getTypeName()
                    + ", not " + javaType.getTypeName());
        }
        return (T) values.get(index);
    }

    public Object valueAt(int index) {
        return values.get(index);
    }

    public Class<?> javaTypeAt(int index) {
        return javaTypes.get(index);
    }

    public List<String> labels() {
        return labels;
    }

    public List<SqlType> sqlTypes() {
        return sqlTypes;
    }

    int indexOf(String label) {
        if (duplicateLabels.contains(label)) {
            throw new MappingException("Result contains duplicate label '" + label + "'");
        }
        Integer index = labelIndexes.get(label);
        if (index == null) {
            throw new MappingException("Result does not contain label '" + label + "'");
        }
        return index;
    }

    Set<String> duplicateLabels() {
        return duplicateLabels;
    }

    RowShape shape() {
        return shape;
    }

    @SuppressWarnings("unchecked")
    private static <T> Class<T> rawClass(Class<?> javaType) {
        return (Class<T>) javaType;
    }

    record RowShape(String dialectId, long codecConfigurationId, List<Column> columns) {
        record Column(String label, Class<?> javaType, SqlType sqlType) {
        }
    }
}
