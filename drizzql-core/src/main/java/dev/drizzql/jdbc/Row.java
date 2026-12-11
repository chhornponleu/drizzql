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
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

public final class Row {
    private final Plan plan;
    private final Object[] values;

    private Row(Plan plan, Object[] values) {
        this.plan = plan;
        this.values = values;
    }

    /** Per-result-set metadata and codec selection, computed once and shared by every row. */
    static final class Plan {
        private final List<String> labels;
        private final List<SqlType> sqlTypes;
        private final List<Class<?>> javaTypes;
        private final Map<Expression<?>, Integer> identityIndexes = new IdentityHashMap<>();
        private final Map<String, Integer> labelIndexes = new HashMap<>();
        private final Set<String> duplicateLabels = new HashSet<>();
        private final CodecRegistry.ColumnReader<?>[] readers;
        private final RowShape shape;

        Plan(ResultSet resultSet, List<Projection<?>> projections, CodecRegistry codecs, Dialect dialect)
                throws SQLException {
            ResultSetMetaData metadata = resultSet.getMetaData();
            int count = metadata.getColumnCount();
            if (count != projections.size()) {
                throw new MappingException("Projected " + projections.size() + " expressions but received "
                        + count + " result columns");
            }
            List<String> labels = new ArrayList<>(count);
            List<SqlType> sqlTypes = new ArrayList<>(count);
            List<Class<?>> javaTypes = new ArrayList<>(count);
            List<RowShape.Column> shapeColumns = new ArrayList<>(count);
            readers = new CodecRegistry.ColumnReader<?>[count];
            for (int index = 0; index < count; index++) {
                Expression<?> expression = projections.get(index).expression();
                String label = metadata.getColumnLabel(index + 1);
                Class<?> javaType = expression.javaType();
                SqlType sqlType = expression instanceof Column<?> column
                        ? column.sqlType()
                        : SqlType.infer(javaType);
                readers[index] = codecs.reader(rawClass(javaType), sqlType, dialect);
                labels.add(label);
                sqlTypes.add(sqlType);
                javaTypes.add(javaType);
                identityIndexes.putIfAbsent(expression, index);
                if (labelIndexes.putIfAbsent(label, index) != null) {
                    duplicateLabels.add(label);
                }
                shapeColumns.add(new RowShape.Column(label, javaType, sqlType));
            }
            this.labels = List.copyOf(labels);
            this.sqlTypes = List.copyOf(sqlTypes);
            this.javaTypes = List.copyOf(javaTypes);
            this.shape = new RowShape(dialect.id(), codecs.configurationId(), List.copyOf(shapeColumns));
        }

        Row read(ResultSet resultSet) throws SQLException {
            Object[] values = new Object[readers.length];
            for (int index = 0; index < values.length; index++) {
                values[index] = readAt(resultSet, index);
            }
            return new Row(this, values);
        }

        Object readAt(ResultSet resultSet, int columnIndex) throws SQLException {
            return readers[columnIndex].read(resultSet, columnIndex + 1);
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
    }

    static Plan plan(
            ResultSet resultSet,
            List<Projection<?>> projections,
            CodecRegistry codecs,
            Dialect dialect) throws SQLException {
        return new Plan(resultSet, projections, codecs, dialect);
    }

    static List<Projection<?>> columnProjections(List<Column<?>> columns) {
        List<Projection<?>> projections = new ArrayList<>(columns.size());
        for (Column<?> column : columns) {
            projections.add(new Projection<>(column, null));
        }
        return projections;
    }

    @SuppressWarnings("unchecked")
    public <T> T get(Expression<T> expression) {
        Integer index = plan.identityIndexes.get(Objects.requireNonNull(expression, "expression"));
        if (index == null) {
            throw new MappingException("Expression is not part of this row: " + expression);
        }
        return (T) values[index];
    }

    @SuppressWarnings("unchecked")
    public <T> T get(String label, Class<T> javaType) {
        int index = indexOf(Objects.requireNonNull(label, "label"));
        Class<?> actual = plan.javaTypes.get(index);
        if (actual != javaType) {
            throw new MappingException("Column " + label + " maps to " + actual.getTypeName()
                    + ", not " + javaType.getTypeName());
        }
        return (T) values[index];
    }

    public Object valueAt(int index) {
        return values[index];
    }

    public Class<?> javaTypeAt(int index) {
        return plan.javaTypes.get(index);
    }

    public List<String> labels() {
        return plan.labels;
    }

    public List<SqlType> sqlTypes() {
        return plan.sqlTypes;
    }

    int indexOf(String label) {
        return plan.indexOf(label);
    }

    Set<String> duplicateLabels() {
        return plan.duplicateLabels();
    }

    Plan plan() {
        return plan;
    }

    RowShape shape() {
        return plan.shape();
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
