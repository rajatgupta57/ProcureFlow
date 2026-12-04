package com.procureflow.settings;

import com.procureflow.auth.AuthPrincipal;
import com.procureflow.settings.dto.SystemSettingResponse;
import com.procureflow.settings.dto.UpdateSystemSettingRequest;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin/settings")
@PreAuthorize("hasRole('ADMIN')")
public class SystemSettingsController {
    private final SystemSettingsService service;

    public SystemSettingsController(SystemSettingsService service) {
        this.service = service;
    }

    @GetMapping
    public List<SystemSettingResponse> list() {
        return service.listSettings();
    }

    @GetMapping("/{key}")
    public SystemSettingResponse getByKey(@PathVariable String key) {
        return service.getSetting(key);
    }

    @PutMapping("/{key}")
    public SystemSettingResponse update(
            @AuthenticationPrincipal AuthPrincipal actor,
            @PathVariable String key,
            @Valid @RequestBody UpdateSystemSettingRequest request) {
        return service.updateSetting(actor.id(), key, request.value());
    }
}
