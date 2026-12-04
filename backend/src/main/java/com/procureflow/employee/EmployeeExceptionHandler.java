package com.procureflow.employee;

import com.procureflow.employee.exception.DuplicateEmployeeException;
import com.procureflow.employee.exception.EmployeeNotFoundException;
import com.procureflow.employee.exception.InvalidManagerException;
import com.procureflow.employee.exception.InvalidUserQueryException;
import com.procureflow.employee.exception.InvalidUserStateException;
import java.net.URI;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class EmployeeExceptionHandler {
    @ExceptionHandler(EmployeeNotFoundException.class)
    public ResponseEntity<ProblemDetail> handleNotFound(EmployeeNotFoundException exception) {
        return problem(HttpStatus.NOT_FOUND, "Employee Not Found", exception.getMessage(),
                "/errors/employee-not-found");
    }

    @ExceptionHandler(DuplicateEmployeeException.class)
    public ResponseEntity<ProblemDetail> handleDuplicate(DuplicateEmployeeException exception) {
        ProblemDetail detail = create(HttpStatus.CONFLICT, "Employee Conflict", exception.getMessage(),
                "/errors/employee-conflict");
        detail.setProperty("invalidParams", List.of(Map.of("field", "email", "reason", "must be unique")));
        return ResponseEntity.status(HttpStatus.CONFLICT).body(detail);
    }

    @ExceptionHandler(InvalidManagerException.class)
    public ResponseEntity<ProblemDetail> handleInvalidManager(InvalidManagerException exception) {
        ProblemDetail detail = create(HttpStatus.BAD_REQUEST, "Invalid Manager", exception.getMessage(),
                "/errors/invalid-manager");
        detail.setProperty("invalidParams", List.of(Map.of("field", "managerId",
                "reason", "must reference an active user with the MANAGER role")));
        return ResponseEntity.badRequest().body(detail);
    }

    @ExceptionHandler(InvalidUserQueryException.class)
    public ResponseEntity<ProblemDetail> handleInvalidQuery(InvalidUserQueryException exception) {
        return problem(HttpStatus.BAD_REQUEST, "Invalid User Query", exception.getMessage(),
                "/errors/invalid-user-query");
    }

    @ExceptionHandler(InvalidUserStateException.class)
    public ResponseEntity<ProblemDetail> handleInvalidState(InvalidUserStateException exception) {
        return problem(HttpStatus.CONFLICT, "Invalid User State", exception.getMessage(),
                "/errors/invalid-user-state");
    }

    private ResponseEntity<ProblemDetail> problem(HttpStatus status, String title, String message, String path) {
        return ResponseEntity.status(status).body(create(status, title, message, path));
    }

    private ProblemDetail create(HttpStatus status, String title, String message, String path) {
        ProblemDetail detail = ProblemDetail.forStatusAndDetail(status, message);
        detail.setType(URI.create("https://api.procureflow.com" + path));
        detail.setTitle(title);
        detail.setProperty("timestamp", Instant.now());
        return detail;
    }
}
