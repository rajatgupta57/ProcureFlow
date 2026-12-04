package com.procureflow.settings;

import com.procureflow.audit.AuditAction;
import com.procureflow.audit.AuditService;
import com.procureflow.employee.EmployeeRepository;
import com.procureflow.employee.EmployeeRole;
import com.procureflow.employee.exception.EmployeeNotFoundException;
import com.procureflow.settings.dto.SystemSettingResponse;
import com.procureflow.settings.exception.InvalidSystemSettingException;
import com.procureflow.settings.exception.SystemSettingNotFoundException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@Service
public class SystemSettingsService {
    public static final String INVOICE_ROUNDING_TOLERANCE_INR = "INVOICE_ROUNDING_TOLERANCE_INR";
    public static final BigDecimal MIN_ROUNDING_TOLERANCE_INR = new BigDecimal("0.00");
    public static final BigDecimal MAX_ROUNDING_TOLERANCE_INR = new BigDecimal("10.00");

    private final SystemSettingRepository repository;
    private final EmployeeRepository employees;
    private final AuditService audit;
    private final ConcurrentHashMap<String, BigDecimal> decimalCache = new ConcurrentHashMap<>();

    public SystemSettingsService(SystemSettingRepository repository, EmployeeRepository employees, AuditService audit) {
        this.repository = repository;
        this.employees = employees;
        this.audit = audit;
    }

    @Transactional(readOnly = true)
    public List<SystemSettingResponse> listSettings() {
        return repository.findAllByOrderByKeyAsc().stream()
                .map(SystemSettingResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public SystemSettingResponse getSetting(String key) {
        String normalizedKey = normalizeKey(key);
        SystemSetting setting = repository.findById(normalizedKey)
                .orElseThrow(() -> new SystemSettingNotFoundException(normalizedKey));
        return SystemSettingResponse.from(setting);
    }

    @Transactional(readOnly = true)
    public BigDecimal getRoundingToleranceInr() {
        BigDecimal cached = decimalCache.get(INVOICE_ROUNDING_TOLERANCE_INR);
        if (cached != null) {
            return cached;
        }
        SystemSetting setting = repository.findById(INVOICE_ROUNDING_TOLERANCE_INR)
                .orElseThrow(() -> new SystemSettingNotFoundException(INVOICE_ROUNDING_TOLERANCE_INR));
        BigDecimal validated = validatePersistedRoundingTolerance(setting);
        decimalCache.put(INVOICE_ROUNDING_TOLERANCE_INR, validated);
        return validated;
    }

    @Transactional
    public SystemSettingResponse updateSetting(UUID adminUserId, String key, String rawValue) {
        if (adminUserId == null || !employees.existsByIdAndRoleAndActiveTrue(adminUserId, EmployeeRole.ADMIN)) {
            throw new EmployeeNotFoundException(adminUserId);
        }
        String normalizedKey = normalizeKey(key);
        SystemSetting setting = repository.findByKeyForUpdate(normalizedKey)
                .orElseThrow(() -> new SystemSettingNotFoundException(normalizedKey));

        if (!INVOICE_ROUNDING_TOLERANCE_INR.equals(normalizedKey)
                || setting.getValueType() != SettingValueType.DECIMAL_INR) {
            throw new InvalidSystemSettingException("Unsupported system setting update for key: " + normalizedKey);
        }

        BigDecimal parsed = parseAndValidateRoundingTolerance(rawValue);
        String previousValue = setting.getNumericValue() == null
                ? "null"
                : setting.getNumericValue().toPlainString();

        setting.updateDecimalValue(parsed, adminUserId);
        SystemSetting saved = repository.saveAndFlush(setting);

        UUID entityId = UUID.nameUUIDFromBytes(saved.getKey().getBytes(StandardCharsets.UTF_8));
        audit.record(adminUserId, AuditAction.SYSTEM_SETTING_UPDATED, "SYSTEM_SETTING", entityId, Map.of(
                "key", saved.getKey(),
                "previousValue", previousValue,
                "newValue", parsed.toPlainString()));

        updateCacheAfterCommit(saved.getKey(), parsed);
        return SystemSettingResponse.from(saved);
    }

    public void evictCache() {
        decimalCache.clear();
    }

    public void evictCache(String key) {
        if (key != null) {
            decimalCache.remove(key.trim());
        }
    }

    private void updateCacheAfterCommit(String key, BigDecimal value) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    decimalCache.put(key, value);
                }
            });
        } else {
            decimalCache.put(key, value);
        }
    }

    private BigDecimal validatePersistedRoundingTolerance(SystemSetting setting) {
        if (setting.getValueType() != SettingValueType.DECIMAL_INR || setting.getNumericValue() == null) {
            throw new InvalidSystemSettingException(
                    "Persisted setting " + setting.getKey() + " is missing a valid DECIMAL_INR value");
        }
        return validateRoundingToleranceRange(setting.getNumericValue());
    }

    private BigDecimal parseAndValidateRoundingTolerance(String rawValue) {
        if (rawValue == null || rawValue.isBlank()) {
            throw new InvalidSystemSettingException("Rounding tolerance value is required");
        }
        BigDecimal parsed;
        try {
            parsed = new BigDecimal(rawValue.trim());
        } catch (NumberFormatException ex) {
            throw new InvalidSystemSettingException("Rounding tolerance must be a valid decimal number", ex);
        }
        return validateRoundingToleranceRange(parsed);
    }

    private BigDecimal validateRoundingToleranceRange(BigDecimal value) {
        if (value == null) {
            throw new InvalidSystemSettingException("Rounding tolerance value is required");
        }
        BigDecimal scaled;
        try {
            scaled = value.setScale(2, RoundingMode.UNNECESSARY);
        } catch (ArithmeticException ex) {
            throw new InvalidSystemSettingException(
                    "Rounding tolerance supports at most two decimal places", ex);
        }
        if (scaled.compareTo(MIN_ROUNDING_TOLERANCE_INR) < 0
                || scaled.compareTo(MAX_ROUNDING_TOLERANCE_INR) > 0) {
            throw new InvalidSystemSettingException(
                    "Rounding tolerance must be between 0.00 and 10.00 INR");
        }
        return scaled;
    }

    private String normalizeKey(String key) {
        if (key == null || key.isBlank()) {
            throw new InvalidSystemSettingException("Setting key is required");
        }
        return key.trim();
    }
}
