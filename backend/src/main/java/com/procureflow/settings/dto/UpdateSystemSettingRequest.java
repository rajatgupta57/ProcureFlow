package com.procureflow.settings.dto;

import jakarta.validation.constraints.NotBlank;

public record UpdateSystemSettingRequest(@NotBlank(message = "Setting value is required") String value) { }
