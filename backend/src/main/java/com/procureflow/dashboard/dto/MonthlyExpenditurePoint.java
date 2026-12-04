package com.procureflow.dashboard.dto;

import java.math.BigDecimal;

public record MonthlyExpenditurePoint(
        String month,
        BigDecimal verifiedInvoicedAmount,
        BigDecimal paidAmount
) { }
