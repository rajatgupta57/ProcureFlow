package com.procureflow.managerapproval;

import com.procureflow.managerapproval.exception.ApprovalAccessException;
import com.procureflow.managerapproval.exception.ApprovalRequestNotFoundException;
import com.procureflow.managerapproval.exception.ApprovalStateException;
import java.net.URI;
import java.time.Instant;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class ManagerApprovalExceptionHandler {
    @ExceptionHandler(ApprovalRequestNotFoundException.class)
    public ResponseEntity<ProblemDetail> notFound(ApprovalRequestNotFoundException exception) {
        return problem(HttpStatus.NOT_FOUND, "Purchase Request Not Found", exception.getMessage(),
                "/errors/purchase-request-not-found");
    }

    @ExceptionHandler(ApprovalAccessException.class)
    public ResponseEntity<ProblemDetail> forbidden(ApprovalAccessException exception) {
        return problem(HttpStatus.FORBIDDEN, "Approval Not Allowed", exception.getMessage(),
                "/errors/approval-not-allowed");
    }

    @ExceptionHandler(ApprovalStateException.class)
    public ResponseEntity<ProblemDetail> conflict(ApprovalStateException exception) {
        return problem(HttpStatus.CONFLICT, "Approval State Conflict", exception.getMessage(),
                "/errors/approval-state-conflict");
    }

    private ResponseEntity<ProblemDetail> problem(HttpStatus status, String title, String message, String path) {
        ProblemDetail detail = ProblemDetail.forStatusAndDetail(status, message);
        detail.setType(URI.create("https://api.procureflow.com" + path));
        detail.setTitle(title);
        detail.setProperty("timestamp", Instant.now());
        return ResponseEntity.status(status).body(detail);
    }
}
