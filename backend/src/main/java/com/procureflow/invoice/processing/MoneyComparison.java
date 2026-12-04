package com.procureflow.invoice.processing;

import com.procureflow.settings.SystemSettingsService;
import java.math.BigDecimal;
import java.math.RoundingMode;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * Centralizes monetary comparisons with a configurable INR rounding tolerance
 * backed by persisted system settings while keeping overbilling checks strict.
 */
@Component
public class MoneyComparison {
    private static final BigDecimal DEFAULT_TOLERANCE = new BigDecimal("0.50");
    private static final BigDecimal MAX_TOLERANCE = new BigDecimal("10.00");

    private final SystemSettingsService settingsService;
    private final BigDecimal fallbackTolerance;

    public MoneyComparison() {
        this(DEFAULT_TOLERANCE);
    }

    public MoneyComparison(BigDecimal roundingTolerance) {
        if (roundingTolerance == null || roundingTolerance.signum() < 0
                || roundingTolerance.compareTo(MAX_TOLERANCE) > 0) {
            throw new IllegalStateException("Rounding tolerance must be between 0.00 and 10.00 INR");
        }
        this.settingsService = null;
        this.fallbackTolerance = roundingTolerance.setScale(2, RoundingMode.HALF_UP);
    }

    @Autowired
    public MoneyComparison(SystemSettingsService settingsService) {
        this.settingsService = settingsService;
        this.fallbackTolerance = null;
    }

    public BigDecimal getRoundingTolerance() {
        if (settingsService != null) {
            return settingsService.getRoundingToleranceInr();
        }
        return fallbackTolerance;
    }

    public boolean matchesWithinTolerance(BigDecimal expected, BigDecimal actual) {
        return matchesWithinTolerance(expected, actual, getRoundingTolerance());
    }

    public boolean matchesWithinTolerance(BigDecimal expected, BigDecimal actual, BigDecimal tolerance) {
        if (expected == null || actual == null || tolerance == null) {
            return false;
        }
        BigDecimal diff = expected.setScale(2, RoundingMode.HALF_UP)
                .subtract(actual.setScale(2, RoundingMode.HALF_UP))
                .abs();
        return diff.compareTo(tolerance.setScale(2, RoundingMode.HALF_UP)) <= 0;
    }

    public boolean exceedsStrict(BigDecimal actual, BigDecimal limit) {
        if (actual == null || limit == null) {
            return false;
        }
        return actual.setScale(2, RoundingMode.HALF_UP)
                .compareTo(limit.setScale(2, RoundingMode.HALF_UP)) > 0;
    }
}
