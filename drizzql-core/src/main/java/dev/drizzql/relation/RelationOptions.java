package dev.drizzql.relation;

public record RelationOptions(Integer bindBudget) {
    public RelationOptions {
        if (bindBudget != null && bindBudget <= 0) {
            throw new IllegalArgumentException("bindBudget must be positive");
        }
    }

    public static RelationOptions defaults() {
        return new RelationOptions(null);
    }

    public static RelationOptions bindBudget(int bindBudget) {
        return new RelationOptions(bindBudget);
    }
}
