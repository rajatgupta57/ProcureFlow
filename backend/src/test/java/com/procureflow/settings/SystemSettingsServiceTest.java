package com.procureflow.settings;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.procureflow.audit.AuditAction;
import com.procureflow.audit.AuditService;
import com.procureflow.employee.EmployeeRepository;
import com.procureflow.employee.EmployeeRole;
import com.procureflow.employee.exception.EmployeeNotFoundException;
import com.procureflow.settings.dto.SystemSettingResponse;
import com.procureflow.settings.exception.InvalidSystemSettingException;
import com.procureflow.settings.exception.SystemSettingNotFoundException;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class SystemSettingsServiceTest {
    private SystemSettingRepository repository;
    private EmployeeRepository employees;
    private AuditService audit;
    private SystemSettingsService service;

    @BeforeEach
    void setUp() {
        repository = mock(SystemSettingRepository.class);
        employees = mock(EmployeeRepository.class);
        audit = mock(AuditService.class);
        service = new SystemSettingsService(repository, employees, audit);
    }

    @Test
    void loadsDefaultRoundingToleranceAndCachesSubsequentReads() {
        SystemSetting setting = new SystemSetting(
                SystemSettingsService.INVOICE_ROUNDING_TOLERANCE_INR,
                SettingValueType.DECIMAL_INR,
                new BigDecimal("0.50"),
                null,
                "Tolerance",
                null);
        when(repository.findById(SystemSettingsService.INVOICE_ROUNDING_TOLERANCE_INR))
                .thenReturn(Optional.of(setting));

        assertEquals(new BigDecimal("0.50"), service.getRoundingToleranceInr());
        assertEquals(new BigDecimal("0.50"), service.getRoundingToleranceInr());
        verify(repository, times(1)).findById(SystemSettingsService.INVOICE_ROUNDING_TOLERANCE_INR);
    }

    @Test
    void updatesToleranceWithinBoundsRefreshesCacheAndRecordsAudit() {
        UUID adminId = UUID.randomUUID();
        SystemSetting setting = new SystemSetting(
                SystemSettingsService.INVOICE_ROUNDING_TOLERANCE_INR,
                SettingValueType.DECIMAL_INR,
                new BigDecimal("0.50"),
                null,
                "Tolerance",
                null);
        when(employees.existsByIdAndRoleAndActiveTrue(adminId, EmployeeRole.ADMIN)).thenReturn(true);
        when(repository.findByKeyForUpdate(SystemSettingsService.INVOICE_ROUNDING_TOLERANCE_INR))
                .thenReturn(Optional.of(setting));
        when(repository.saveAndFlush(any(SystemSetting.class))).thenAnswer(inv -> inv.getArgument(0));

        SystemSettingResponse zero = service.updateSetting(adminId, SystemSettingsService.INVOICE_ROUNDING_TOLERANCE_INR, "0.00");
        assertEquals(new BigDecimal("0.00"), zero.numericValue());
        assertEquals(new BigDecimal("0.00"), service.getRoundingToleranceInr());

        SystemSettingResponse max = service.updateSetting(adminId, SystemSettingsService.INVOICE_ROUNDING_TOLERANCE_INR, "10.00");
        assertEquals(new BigDecimal("10.00"), max.numericValue());
        assertEquals(adminId, max.updatedBy());
        assertEquals(new BigDecimal("10.00"), service.getRoundingToleranceInr());

        verify(audit, times(2)).record(eq(adminId), eq(AuditAction.SYSTEM_SETTING_UPDATED),
                eq("SYSTEM_SETTING"), any(UUID.class), any());
    }

    @Test
    void rejectsInvalidUpdateValuesAndNonAdminUsers() {
        UUID adminId = UUID.randomUUID();
        SystemSetting setting = new SystemSetting(
                SystemSettingsService.INVOICE_ROUNDING_TOLERANCE_INR,
                SettingValueType.DECIMAL_INR,
                new BigDecimal("0.50"),
                null,
                "Tolerance",
                null);
        when(employees.existsByIdAndRoleAndActiveTrue(adminId, EmployeeRole.ADMIN)).thenReturn(true);
        when(repository.findByKeyForUpdate(SystemSettingsService.INVOICE_ROUNDING_TOLERANCE_INR))
                .thenReturn(Optional.of(setting));

        for (String invalid : List.of("", "  ", "abc", "-0.01", "10.01", "1.234")) {
            assertThrows(InvalidSystemSettingException.class,
                    () -> service.updateSetting(adminId, SystemSettingsService.INVOICE_ROUNDING_TOLERANCE_INR, invalid));
        }

        UUID nonAdminId = UUID.randomUUID();
        when(employees.existsByIdAndRoleAndActiveTrue(nonAdminId, EmployeeRole.ADMIN)).thenReturn(false);
        assertThrows(EmployeeNotFoundException.class,
                () -> service.updateSetting(nonAdminId, SystemSettingsService.INVOICE_ROUNDING_TOLERANCE_INR, "1.00"));
    }

    @Test
    void missingOrInvalidPersistedSettingThrowsInsteadOfSilentlyResetting() {
        when(repository.findById(SystemSettingsService.INVOICE_ROUNDING_TOLERANCE_INR))
                .thenReturn(Optional.empty());
        assertThrows(SystemSettingNotFoundException.class, () -> service.getRoundingToleranceInr());

        SystemSetting corrupted = new SystemSetting(
                SystemSettingsService.INVOICE_ROUNDING_TOLERANCE_INR,
                SettingValueType.DECIMAL_INR,
                new BigDecimal("25.00"),
                null,
                "Corrupted",
                null);
        when(repository.findById(SystemSettingsService.INVOICE_ROUNDING_TOLERANCE_INR))
                .thenReturn(Optional.of(corrupted));
        assertThrows(InvalidSystemSettingException.class, () -> service.getRoundingToleranceInr());

        SystemSetting nullValue = new SystemSetting(
                SystemSettingsService.INVOICE_ROUNDING_TOLERANCE_INR,
                SettingValueType.DECIMAL_INR,
                null,
                null,
                "Null",
                null);
        when(repository.findById(SystemSettingsService.INVOICE_ROUNDING_TOLERANCE_INR))
                .thenReturn(Optional.of(nullValue));
        assertThrows(InvalidSystemSettingException.class, () -> service.getRoundingToleranceInr());
    }
}
