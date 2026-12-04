package com.procureflow.invoice.processing;

import java.math.BigDecimal;
import java.math.RoundingMode;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Centralizes monetary comparisons with a configurable INR rounding tolerance
 * while keeping overbilling checks strict.
 */
@Component
public class MoneyComparison {
    private static final BigDecimal DEFAULT_TOLERANCE = new BigDecimal("0.50");
    private static final BigDecimal MAX_TOLERANCE = new BigDecimal("10.00");

    private final BigDecimal roundingTolerance;

    public MoneyComparison() {
        this(DEFAULT_TOLERANCE);
    }

    @Autowired
    public MoneyComparison(@Value("${procureflow.matching.rounding-tolerance-inr:0.50}") BigDecimal roundingTolerance) {
        if (roundingTolerance == null || roundingTolerance.signum() < 0
                || roundingTolerance.compareTo(MAX_TOLERANCE) > 0) {
            throw new IllegalStateException("Rounding tolerance must be between 0.00 and 10.00 INR");
        }
        this.roundingTolerance = roundingTolerance.setScale(2, RoundingMode.HALF_UP);
    }

    public BigDecimal getRoundingTolerance() {
        return roundingTolerance;
    }

    public boolean matchesWithinTolerance(BigDecimal expected, BigDecimal actual) {
        if (expected == null || actual == null) {
            return false;
        }
        BigDecimal diff = expected.setScale(2, RoundingMode.HALF_UP)
                .subtract(actual.setScale(2, RoundingMode.HALF_UP))
                .abs();
        return diff.compareTo(roundingTolerance) <= 0;
    }

    public boolean exceedsStrict(BigDecimal actual, BigDecimal limit) {
        if (actual == null || limit == null) {
            return false;
        }
        return actual.setScale(2, RoundingMode.HALF_UP)
                .compareTo(limit.setScale(2, RoundingMode.HALF_UP)) > 0;
    }
}
