package com.mindvault.model;
import java.util.UUID;
public record Subject(UUID id, String code, String name, String description) {
    public Subject {
        if (id == null) throw new IllegalArgumentException("Subject id is required");
        if (code == null || code.isBlank()) throw new IllegalArgumentException("Subject code is required");
        if (name == null || name.isBlank()) throw new IllegalArgumentException("Subject name is required");
        code = code.strip(); name = name.strip();
        description = description == null ? "" : description;
    }
}
