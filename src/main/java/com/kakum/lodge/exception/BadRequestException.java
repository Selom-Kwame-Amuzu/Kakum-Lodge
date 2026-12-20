package com.kakum.lodge.exception;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

public class BadRequestException extends RuntimeException {

    private final Map<String, String> fields;

    public BadRequestException(String message) {
        this(message, Map.of());
    }

    public BadRequestException(String message, Map<String, String> fields) {
        super(message);
        this.fields = Collections.unmodifiableMap(new LinkedHashMap<>(fields));
    }

    public Map<String, String> getFields() {
        return fields;
    }
}
