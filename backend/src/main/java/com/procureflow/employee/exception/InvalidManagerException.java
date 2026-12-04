package com.procureflow.employee.exception;

import java.util.UUID;

public class InvalidManagerException extends RuntimeException {
    public InvalidManagerException(UUID id) {
        super("Manager must reference an active user with the MANAGER role: " + id);
    }

    public InvalidManagerException(String message) {
        super(message);
    }
}
