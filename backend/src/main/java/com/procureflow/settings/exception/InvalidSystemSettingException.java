package com.procureflow.settings.exception;

public class InvalidSystemSettingException extends RuntimeException {
    public InvalidSystemSettingException(String message) {
        super(message);
    }

    public InvalidSystemSettingException(String message, Throwable cause) {
        super(message, cause);
    }
}
