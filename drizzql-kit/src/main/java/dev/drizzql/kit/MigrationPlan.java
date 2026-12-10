package dev.drizzql.kit;

import java.util.List;
import java.util.stream.Collectors;

public record MigrationPlan(List<String> statements, List<ReviewItem> reviewItems) {
    public MigrationPlan {
        statements = List.copyOf(statements);
        reviewItems = List.copyOf(reviewItems);
    }

    public boolean isEmpty() {
        return statements.isEmpty() && reviewItems.isEmpty();
    }

    public String sql() {
        return statements.stream().collect(Collectors.joining(";\n")) + (statements.isEmpty() ? "" : ";");
    }
}
