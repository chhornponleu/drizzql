package dev.drizzql.kit;

import dev.drizzql.sql.Dialect;
import java.sql.SQLException;
import java.util.List;
import javax.sql.DataSource;

public final class SchemaKit {
    private final DataSource dataSource;
    private final SchemaDefinition expected;
    private final Dialect dialect;

    public SchemaKit(DataSource dataSource, SchemaDefinition expected, Dialect dialect) {
        this.dataSource = dataSource;
        this.expected = expected;
        this.dialect = dialect;
    }

    public MigrationPlan generate() throws SQLException {
        return new MigrationGenerator(dataSource, expected, dialect).generate();
    }

    public List<SchemaDrift> check() throws SQLException {
        return new SchemaChecker(dataSource, expected, dialect).check();
    }
}
