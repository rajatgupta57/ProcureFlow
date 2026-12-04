package com.procureflow.settings;

import com.procureflow.settings.exception.InvalidSystemSettingException;
import com.procureflow.settings.exception.SystemSettingNotFoundException;
import java.net.URI;
import java.time.Instant;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class SystemSettingsExceptionHandler {

    @ExceptionHandler(SystemSettingNotFoundException.class)
    public ResponseEntity<ProblemDetail> handleNotFound(SystemSettingNotFoundException exception) {
        return problem(HttpStatus.NOT_FOUND, "System Setting Not Found", exception.getMessage(),
                "/errors/system-setting-not-found");
    }

    @ExceptionHandler(InvalidSystemSettingException.class)
    public ResponseEntity<ProblemDetail> handleInvalid(InvalidSystemSettingException exception) {
        return problem(HttpStatus.BAD_REQUEST, "Invalid System Setting", exception.getMessage(),
                "/errors/invalid-system-setting");
    }

    private ResponseEntity<ProblemDetail> problem(HttpStatus status, String title, String message, String path) {
        ProblemDetail detail = ProblemDetail.forStatusAndDetail(status, message);
        detail.setType(URI.create("https://api.procureflow.com" + path));
        detail.setTitle(title);
        detail.setProperty("timestamp", Instant.now());
        return ResponseEntity.status(status).body(detail);
    }
}
