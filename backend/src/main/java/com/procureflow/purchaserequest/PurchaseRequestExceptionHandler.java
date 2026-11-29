package com.procureflow.purchaserequest;

import com.procureflow.purchaserequest.exception.InvalidPurchaseRequestException;
import com.procureflow.purchaserequest.exception.PurchaseRequestNotFoundException;
import com.procureflow.purchaserequest.exception.PurchaseRequestStateException;
import java.net.URI;
import java.time.Instant;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class PurchaseRequestExceptionHandler {
    @ExceptionHandler(PurchaseRequestNotFoundException.class)
    public ResponseEntity<ProblemDetail> handleNotFound(PurchaseRequestNotFoundException exception) {
        return problem(HttpStatus.NOT_FOUND, "Purchase Request Not Found", exception.getMessage(),
                "/errors/purchase-request-not-found");
    }

    @ExceptionHandler(InvalidPurchaseRequestException.class)
    public ResponseEntity<ProblemDetail> handleInvalid(InvalidPurchaseRequestException exception) {
        return problem(HttpStatus.BAD_REQUEST, "Invalid Purchase Request", exception.getMessage(),
                "/errors/invalid-purchase-request");
    }

    @ExceptionHandler(PurchaseRequestStateException.class)
    public ResponseEntity<ProblemDetail> handleInvalidState(PurchaseRequestStateException exception) {
        return problem(HttpStatus.CONFLICT, "Purchase Request State Conflict", exception.getMessage(),
                "/errors/purchase-request-state-conflict");
    }

    private ResponseEntity<ProblemDetail> problem(HttpStatus status, String title, String message, String path) {
        ProblemDetail detail = ProblemDetail.forStatusAndDetail(status, message);
        detail.setType(URI.create("https://api.procureflow.com" + path));
        detail.setTitle(title);
        detail.setProperty("timestamp", Instant.now());
        return ResponseEntity.status(status).body(detail);
    }
}
