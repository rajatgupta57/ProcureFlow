package com.procureflow.vendor;

import com.procureflow.vendor.exception.DuplicateVendorException;
import com.procureflow.vendor.exception.InvalidVendorQueryException;
import com.procureflow.vendor.exception.VendorNotFoundException;
import com.procureflow.vendor.exception.VendorStateException;
import java.net.URI;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

@RestControllerAdvice
public class VendorExceptionHandler {
    @ExceptionHandler(VendorNotFoundException.class)
    public ResponseEntity<ProblemDetail> handleNotFound(VendorNotFoundException exception) {
        return problem(HttpStatus.NOT_FOUND, "Vendor Not Found", exception.getMessage(),
                "/errors/vendor-not-found");
    }

    @ExceptionHandler(VendorStateException.class)
    public ResponseEntity<ProblemDetail> handleState(VendorStateException exception) {
        return problem(HttpStatus.CONFLICT, "Vendor State Conflict", exception.getMessage(),
                "/errors/vendor-state-conflict");
    }

    @ExceptionHandler(InvalidVendorQueryException.class)
    public ResponseEntity<ProblemDetail> handleInvalidQuery(InvalidVendorQueryException exception) {
        return problem(HttpStatus.BAD_REQUEST, "Invalid Vendor Query", exception.getMessage(),
                "/errors/invalid-vendor-query");
    }

    @ExceptionHandler(DuplicateVendorException.class)
    public ResponseEntity<ProblemDetail> handleDuplicate(DuplicateVendorException exception) {
        ProblemDetail detail = createProblem(HttpStatus.CONFLICT, "Vendor Conflict", exception.getMessage(),
                "/errors/vendor-conflict");
        detail.setProperty("invalidParams", List.of(Map.of("field", exception.getField(),
                "reason", "must be unique")));
        return ResponseEntity.status(HttpStatus.CONFLICT).body(detail);
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ProblemDetail> handleValidation(MethodArgumentNotValidException exception) {
        ProblemDetail detail = createProblem(HttpStatus.BAD_REQUEST, "Validation Failed",
                "One or more request fields are invalid", "/errors/validation");
        List<Map<String, String>> errors = exception.getBindingResult().getFieldErrors().stream()
                .map(this::fieldError).toList();
        detail.setProperty("invalidParams", errors);
        return ResponseEntity.badRequest().body(detail);
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ProblemDetail> handleInvalidParameter(MethodArgumentTypeMismatchException exception) {
        return problem(HttpStatus.BAD_REQUEST, "Invalid Request Parameter",
                "Parameter '" + exception.getName() + "' has an invalid value", "/errors/invalid-parameter");
    }

    private Map<String, String> fieldError(FieldError error) {
        return Map.of("field", error.getField(), "reason",
                error.getDefaultMessage() == null ? "is invalid" : error.getDefaultMessage());
    }

    private ResponseEntity<ProblemDetail> problem(HttpStatus status, String title, String message, String path) {
        return ResponseEntity.status(status).body(createProblem(status, title, message, path));
    }

    private ProblemDetail createProblem(HttpStatus status, String title, String message, String path) {
        ProblemDetail detail = ProblemDetail.forStatusAndDetail(status, message);
        detail.setType(URI.create("https://api.procureflow.com" + path));
        detail.setTitle(title);
        detail.setProperty("timestamp", Instant.now());
        return detail;
    }
}
