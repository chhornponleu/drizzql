package dev.drizzql.kit;

public record ReviewItem(Kind kind, String object, String message) {
    public enum Kind {
        DESTRUCTIVE,
        AMBIGUOUS_RENAME,
        TYPE_CHANGE,
        TABLE_REBUILD,
        UNSUPPORTED_OBJECT
    }
}
