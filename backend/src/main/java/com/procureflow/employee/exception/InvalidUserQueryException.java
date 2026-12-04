package com.procureflow.employee.exception;

public class InvalidUserQueryException extends RuntimeException {
    public InvalidUserQueryException(String message) {
        super(message);
    }
}
