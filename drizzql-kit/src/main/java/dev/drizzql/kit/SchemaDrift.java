package dev.drizzql.kit;

public record SchemaDrift(Kind kind, String object, String message) {
    public enum Kind {
        STRUCTURAL,
        UNSUPPORTED_OBJECT
    }
}
