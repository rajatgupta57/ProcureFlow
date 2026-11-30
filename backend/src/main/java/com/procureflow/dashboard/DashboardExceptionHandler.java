package com.procureflow.dashboard;

import java.net.URI;
import java.time.Instant;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class DashboardExceptionHandler {
    @ExceptionHandler(DashboardQueryException.class)
    public ResponseEntity<ProblemDetail> handleInvalidQuery(DashboardQueryException exception) {
        ProblemDetail detail = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, exception.getMessage());
        detail.setType(URI.create("https://api.procureflow.com/errors/invalid-dashboard-query"));
        detail.setTitle("Invalid Dashboard Query");
        detail.setProperty("timestamp", Instant.now());
        return ResponseEntity.badRequest().body(detail);
    }
}
