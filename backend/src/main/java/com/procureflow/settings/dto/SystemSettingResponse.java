package com.procureflow.settings.dto;

import com.procureflow.settings.SettingValueType;
import com.procureflow.settings.SystemSetting;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record SystemSettingResponse(
        String key,
        SettingValueType valueType,
        String value,
        BigDecimal numericValue,
        String description,
        UUID updatedBy,
        Instant createdAt,
        Instant updatedAt) {

    public static SystemSettingResponse from(SystemSetting setting) {
        String displayValue = setting.getValueType() == SettingValueType.DECIMAL_INR
                ? (setting.getNumericValue() == null ? null : setting.getNumericValue().toPlainString())
                : setting.getTextValue();
        return new SystemSettingResponse(
                setting.getKey(),
                setting.getValueType(),
                displayValue,
                setting.getNumericValue(),
                setting.getDescription(),
                setting.getUpdatedBy(),
                setting.getCreatedAt(),
                setting.getUpdatedAt());
    }
}
