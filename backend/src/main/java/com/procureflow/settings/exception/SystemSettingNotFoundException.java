package com.procureflow.settings.exception;

public class SystemSettingNotFoundException extends RuntimeException {
    public SystemSettingNotFoundException(String key) {
        super("System setting not found: " + key);
    }
}
