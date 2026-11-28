package com.procureflow.vendor.exception;

public class DuplicateVendorException extends RuntimeException {
    private final String field;

    public DuplicateVendorException(String field) {
        super("A vendor with this " + field + " already exists");
        this.field = field;
    }

    public String getField() { return field; }
}
