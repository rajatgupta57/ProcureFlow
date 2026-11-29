package com.procureflow.employee.exception;

public class DuplicateEmployeeException extends RuntimeException {
    public DuplicateEmployeeException() { super("An employee with this email already exists"); }
}
