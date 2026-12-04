package com.procureflow.dashboard;

import com.procureflow.audit.AuditEventRepository;
import com.procureflow.audit.dto.AuditEventResponse;
import com.procureflow.dashboard.dto.AdminDashboardResponse;
import com.procureflow.dashboard.dto.AuditorDashboardResponse;
import com.procureflow.dashboard.dto.DiscrepancySummary;
import com.procureflow.dashboard.dto.EmployeeDashboardResponse;
import com.procureflow.dashboard.dto.FinanceDashboardResponse;
import com.procureflow.dashboard.dto.ManagerDashboardResponse;
import com.procureflow.dashboard.dto.MonthlyExpenditurePoint;
import com.procureflow.employee.EmployeeRepository;
import com.procureflow.employee.EmployeeRole;
import com.procureflow.invoice.InvoicePaymentStatus;
import com.procureflow.invoice.InvoiceRepository;
import com.procureflow.invoice.InvoiceStatus;
import com.procureflow.invoice.processing.InvoiceDiscrepancyRepository;
import com.procureflow.managerapproval.ApprovalDecisionRepository;
import com.procureflow.managerapproval.ApprovalDecisionType;
import com.procureflow.payment.PaymentRepository;
import com.procureflow.purchaseorder.PurchaseOrderRepository;
import com.procureflow.purchaseorder.PurchaseOrderStatus;
import com.procureflow.purchaserequest.PurchaseRequestRepository;
import com.procureflow.purchaserequest.PurchaseRequestStatus;
import com.procureflow.vendor.VendorRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Aggregates read-only dashboard and reporting summaries per role.
 * Date-range filters apply to both summary aggregations and recent lists using each entity's creation/event timestamp,
 * so status counts reflect current statuses of records created within the selected range.
 */
@Service
@Transactional(readOnly = true)
public class DashboardService {
    private static final Instant MIN_INSTANT = Instant.EPOCH;
    private static final Instant MAX_INSTANT = Instant.parse("9999-12-31T23:59:59Z");

    private final PurchaseRequestRepository purchaseRequests;
    private final ApprovalDecisionRepository approvalDecisions;
    private final PurchaseOrderRepository purchaseOrders;
    private final InvoiceRepository invoices;
    private final PaymentRepository payments;
    private final VendorRepository vendors;
    private final EmployeeRepository employees;
    private final AuditEventRepository auditEvents;
    private final InvoiceDiscrepancyRepository discrepancies;

    public DashboardService(
            PurchaseRequestRepository purchaseRequests,
            ApprovalDecisionRepository approvalDecisions,
            PurchaseOrderRepository purchaseOrders,
            InvoiceRepository invoices,
            PaymentRepository payments,
            VendorRepository vendors,
            EmployeeRepository employees,
            AuditEventRepository auditEvents) {
        this(purchaseRequests, approvalDecisions, purchaseOrders, invoices, payments,
                vendors, employees, auditEvents, null);
    }

    @Autowired
    public DashboardService(
            PurchaseRequestRepository purchaseRequests,
            ApprovalDecisionRepository approvalDecisions,
            PurchaseOrderRepository purchaseOrders,
            InvoiceRepository invoices,
            PaymentRepository payments,
            VendorRepository vendors,
            EmployeeRepository employees,
            AuditEventRepository auditEvents,
            InvoiceDiscrepancyRepository discrepancies) {
        this.purchaseRequests = purchaseRequests;
        this.approvalDecisions = approvalDecisions;
        this.purchaseOrders = purchaseOrders;
        this.invoices = invoices;
        this.payments = payments;
        this.vendors = vendors;
        this.employees = employees;
        this.auditEvents = auditEvents;
        this.discrepancies = discrepancies;
    }

    public EmployeeDashboardResponse getEmployeeDashboard(UUID employeeId, LocalDate fromDate, LocalDate toDate, int recentLimit) {
        DateRange range = resolveRange(fromDate, toDate);
        Pageable limit = limitPageable(recentLimit, 20);

        Map<PurchaseRequestStatus, Long> countsByStatus = toEnumCountMap(
                PurchaseRequestStatus.class,
                purchaseRequests.countByRequestedByGroupedByStatus(employeeId, range.from(), range.to()));
        long totalRequests = sumCounts(countsByStatus.values());
        BigDecimal totalEstimated = zeroIfNull(
                purchaseRequests.sumEstimatedAmountByRequestedBy(employeeId, range.from(), range.to()));

        var recentRequests = purchaseRequests.findRecentByRequestedBy(employeeId, range.from(), range.to(), limit)
                .stream().map(EmployeeDashboardResponse.RecentPurchaseRequestSummary::from).toList();
        var recentActivity = auditEvents.findRecentEmployeePurchaseRequestActivity(employeeId, range.from(), range.to(), limit)
                .stream().map(AuditEventResponse::from).toList();
        long openDiscrepancies = discrepancies != null ? discrepancies.countOpenByEmployee(employeeId) : 0L;

        return new EmployeeDashboardResponse(
                totalRequests, countsByStatus, totalEstimated, recentRequests, recentActivity, openDiscrepancies);
    }

    public ManagerDashboardResponse getManagerDashboard(UUID managerId, LocalDate fromDate, LocalDate toDate, int recentLimit) {
        DateRange range = resolveRange(fromDate, toDate);
        Pageable limit = limitPageable(recentLimit, 20);

        long pendingCount = purchaseRequests.countByAssignedManagerAndStatus(
                managerId, PurchaseRequestStatus.PENDING_APPROVAL, range.from(), range.to());
        Map<ApprovalDecisionType, Long> decisionCounts = toEnumCountMap(
                ApprovalDecisionType.class,
                approvalDecisions.countByManagerGroupedByDecision(managerId, range.from(), range.to()));
        long totalDecisions = sumCounts(decisionCounts.values());

        var pendingRequests = purchaseRequests.findRecentByAssignedManagerAndStatus(
                        managerId, PurchaseRequestStatus.PENDING_APPROVAL, range.from(), range.to(), limit)
                .stream().map(ManagerDashboardResponse.PendingApprovalSummary::from).toList();
        var recentDecisions = approvalDecisions.findRecentByManager(managerId, range.from(), range.to(), limit)
                .stream().map(ManagerDashboardResponse.RecentDecisionSummary::from).toList();
        long teamOpenDiscrepancies = discrepancies != null ? discrepancies.countOpenByManager(managerId) : 0L;

        return new ManagerDashboardResponse(
                pendingCount, totalDecisions, decisionCounts, pendingRequests, recentDecisions, teamOpenDiscrepancies);
    }

    public FinanceDashboardResponse getFinanceDashboard(LocalDate fromDate, LocalDate toDate, int recentLimit) {
        DateRange range = resolveRange(fromDate, toDate);
        Pageable limit = limitPageable(recentLimit, 20);

        Map<PurchaseOrderStatus, Long> poCounts = toEnumCountMap(
                PurchaseOrderStatus.class, purchaseOrders.countGroupedByStatus(range.from(), range.to()));
        BigDecimal totalOrdered = zeroIfNull(purchaseOrders.sumOrderedAmountExcludingCancelled(range.from(), range.to()));

        Map<InvoiceStatus, Long> invoiceCounts = toEnumCountMap(
                InvoiceStatus.class, invoices.countGroupedByStatus(range.from(), range.to()));
        Map<InvoicePaymentStatus, Long> paymentStatusCounts = toEnumCountMap(
                InvoicePaymentStatus.class, invoices.countGroupedByPaymentStatus(range.from(), range.to()));

        long recordedCount = payments.countRecordedPayments(range.from(), range.to());
        BigDecimal totalRecorded = zeroIfNull(payments.sumRecordedPayments(range.from(), range.to()));
        long pendingInvoicesCount = invoices.countVerifiedPendingPayment(range.from(), range.to());
        BigDecimal totalVerified = zeroIfNull(invoices.sumVerifiedAmount(range.from(), range.to()));
        BigDecimal paidAgainstVerified = zeroIfNull(payments.sumRecordedPaymentsForVerifiedInvoices(range.from(), range.to()));
        BigDecimal outstandingPayable = totalVerified.subtract(paidAgainstVerified).max(BigDecimal.ZERO);

        Map<UUID, BigDecimal> paidByVendor = new HashMap<>();
        for (Object[] row : payments.sumRecordedPaymentsByVendor(range.from(), range.to())) {
            paidByVendor.put((UUID) row[0], zeroIfNull((BigDecimal) row[1]));
        }

        List<FinanceDashboardResponse.VendorSpendSummary> spendByVendor = purchaseOrders
                .summarizeSpendByVendor(range.from(), range.to(), limit).stream()
                .map(row -> {
                    UUID vendorId = (UUID) row[0];
                    return new FinanceDashboardResponse.VendorSpendSummary(
                            vendorId,
                            (String) row[1],
                            ((Number) row[2]).longValue(),
                            zeroIfNull((BigDecimal) row[3]),
                            paidByVendor.getOrDefault(vendorId, BigDecimal.ZERO));
                }).toList();

        var recentPendingPayments = invoices.findRecentPendingPaymentInvoices(range.from(), range.to(), limit)
                .stream().map(FinanceDashboardResponse.PendingPaymentInvoiceSummary::from).toList();

        return new FinanceDashboardResponse(
                new FinanceDashboardResponse.PurchaseOrderSummary(sumCounts(poCounts.values()), poCounts, totalOrdered),
                new FinanceDashboardResponse.InvoiceSummary(sumCounts(invoiceCounts.values()), invoiceCounts, paymentStatusCounts),
                new FinanceDashboardResponse.PaymentSummary(recordedCount, totalRecorded, pendingInvoicesCount, totalVerified, outstandingPayable),
                spendByVendor,
                recentPendingPayments,
                buildDiscrepancySummary(range, limit.getPageSize()),
                buildMonthlyExpenditure(fromDate, toDate));
    }

    public AuditorDashboardResponse getAuditorDashboard(LocalDate fromDate, LocalDate toDate, int recentLimit) {
        DateRange range = resolveRange(fromDate, toDate);
        Pageable limit = limitPageable(recentLimit, 50);

        Map<PurchaseRequestStatus, Long> prCounts = toEnumCountMap(
                PurchaseRequestStatus.class, purchaseRequests.countGroupedByStatus(range.from(), range.to()));
        Map<PurchaseOrderStatus, Long> poCounts = toEnumCountMap(
                PurchaseOrderStatus.class, purchaseOrders.countGroupedByStatus(range.from(), range.to()));
        Map<InvoiceStatus, Long> invoiceCounts = toEnumCountMap(
                InvoiceStatus.class, invoices.countGroupedByStatus(range.from(), range.to()));
        BigDecimal totalOrdered = zeroIfNull(purchaseOrders.sumOrderedAmountExcludingCancelled(range.from(), range.to()));
        BigDecimal totalRecorded = zeroIfNull(payments.sumRecordedPayments(range.from(), range.to()));

        long totalAuditEvents = auditEvents.countEventsInRange(range.from(), range.to());
        Map<String, Long> byAction = toStringCountMap(auditEvents.countGroupedByAction(range.from(), range.to()));
        Map<String, Long> byEntityType = toStringCountMap(auditEvents.countGroupedByEntityType(range.from(), range.to()));
        var recentEvents = auditEvents.findRecentEvents(range.from(), range.to(), limit)
                .stream().map(AuditEventResponse::from).toList();

        return new AuditorDashboardResponse(
                new AuditorDashboardResponse.ProcurementOverview(
                        sumCounts(prCounts.values()), prCounts,
                        sumCounts(poCounts.values()), poCounts,
                        sumCounts(invoiceCounts.values()), invoiceCounts,
                        totalOrdered, totalRecorded),
                new AuditorDashboardResponse.AuditSummary(totalAuditEvents, byAction, byEntityType),
                recentEvents,
                buildDiscrepancySummary(range, limit.getPageSize()),
                buildMonthlyExpenditure(fromDate, toDate));
    }

    public AdminDashboardResponse getAdminDashboard(LocalDate fromDate, LocalDate toDate, int recentLimit) {
        DateRange range = resolveRange(fromDate, toDate);
        Pageable limit = limitPageable(recentLimit, 50);

        long activeUsers = employees.countByActiveTrue();
        long inactiveUsers = employees.countByActiveFalse();
        Map<EmployeeRole, Long> roleCounts = toEnumCountMap(EmployeeRole.class, employees.countGroupedByRole());

        long activeVendors = vendors.countByIsActiveTrue();
        long inactiveVendors = vendors.countByIsActiveFalse();

        Map<PurchaseRequestStatus, Long> prCounts = toEnumCountMap(
                PurchaseRequestStatus.class, purchaseRequests.countGroupedByStatus(range.from(), range.to()));
        BigDecimal totalEstimatedPr = zeroIfNull(purchaseRequests.sumEstimatedAmount(range.from(), range.to()));

        Map<PurchaseOrderStatus, Long> poCounts = toEnumCountMap(
                PurchaseOrderStatus.class, purchaseOrders.countGroupedByStatus(range.from(), range.to()));
        BigDecimal totalOrdered = zeroIfNull(purchaseOrders.sumOrderedAmountExcludingCancelled(range.from(), range.to()));

        Map<InvoiceStatus, Long> invoiceCounts = toEnumCountMap(
                InvoiceStatus.class, invoices.countGroupedByStatus(range.from(), range.to()));
        Map<InvoicePaymentStatus, Long> paymentStatusCounts = toEnumCountMap(
                InvoicePaymentStatus.class, invoices.countGroupedByPaymentStatus(range.from(), range.to()));

        long recordedCount = payments.countRecordedPayments(range.from(), range.to());
        BigDecimal totalRecorded = zeroIfNull(payments.sumRecordedPayments(range.from(), range.to()));
        BigDecimal totalVerified = zeroIfNull(invoices.sumVerifiedAmount(range.from(), range.to()));
        BigDecimal paidAgainstVerified = zeroIfNull(payments.sumRecordedPaymentsForVerifiedInvoices(range.from(), range.to()));
        BigDecimal outstandingPayable = totalVerified.subtract(paidAgainstVerified).max(BigDecimal.ZERO);

        var recentActivity = auditEvents.findRecentEvents(range.from(), range.to(), limit)
                .stream().map(AuditEventResponse::from).toList();

        return new AdminDashboardResponse(
                new AdminDashboardResponse.EmployeeSummary(activeUsers + inactiveUsers, activeUsers, inactiveUsers, roleCounts),
                new AdminDashboardResponse.VendorSummary(activeVendors + inactiveVendors, activeVendors, inactiveVendors),
                new AdminDashboardResponse.PurchaseRequestSummary(sumCounts(prCounts.values()), prCounts, totalEstimatedPr),
                new AdminDashboardResponse.PurchaseOrderSummary(sumCounts(poCounts.values()), poCounts, totalOrdered),
                new AdminDashboardResponse.InvoiceSummary(sumCounts(invoiceCounts.values()), invoiceCounts, paymentStatusCounts),
                new AdminDashboardResponse.PaymentSummary(recordedCount, totalRecorded, outstandingPayable),
                recentActivity,
                buildDiscrepancySummary(range, limit.getPageSize()),
                buildMonthlyExpenditure(fromDate, toDate));
    }

    private DiscrepancySummary buildDiscrepancySummary(DateRange range, int alertLimit) {
        if (discrepancies == null) {
            return new DiscrepancySummary(0L, 0L, 0L, Map.of(), List.of());
        }
        long openCount = discrepancies.countByStatus("OPEN");
        Instant agingCutoff = Instant.now().minus(7, ChronoUnit.DAYS);
        long agingOpenCount = discrepancies.countByStatusAndCreatedAtBefore("OPEN", agingCutoff);
        long resolvedInPeriod = discrepancies.countByStatusInAndResolvedAtGreaterThanEqualAndResolvedAtLessThan(
                List.of("RESOLVED", "DISMISSED"), range.from(), range.to());
        Map<String, Long> openByType = toStringCountMap(discrepancies.countOpenGroupedByType());
        List<DiscrepancySummary.RecentDiscrepancyAlert> recentOpen = discrepancies.findRecentOpenAlerts(alertLimit)
                .stream()
                .map(row -> new DiscrepancySummary.RecentDiscrepancyAlert(
                        toUuid(row[0]),
                        toUuid(row[1]),
                        (String) row[2],
                        (String) row[3],
                        (String) row[4],
                        (String) row[5],
                        toInstant(row[6])))
                .toList();
        return new DiscrepancySummary(openCount, agingOpenCount, resolvedInPeriod, openByType, recentOpen);
    }

    private List<MonthlyExpenditurePoint> buildMonthlyExpenditure(LocalDate fromDate, LocalDate toDate) {
        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        LocalDate effectiveTo = toDate != null ? toDate : today;
        LocalDate effectiveFrom = fromDate != null
                ? fromDate
                : effectiveTo.withDayOfMonth(1).minusMonths(5);

        YearMonth startYm = YearMonth.from(effectiveFrom);
        YearMonth endYm = YearMonth.from(effectiveTo);
        if (startYm.plusMonths(23).isBefore(endYm)) {
            startYm = endYm.minusMonths(23);
            effectiveFrom = startYm.atDay(1);
        }

        Map<String, BigDecimal> verifiedByMonth = toMonthAmountMap(
                invoices.sumMonthlyVerifiedInvoicedAmount(effectiveFrom, effectiveTo));
        Map<String, BigDecimal> paidByMonth = toMonthAmountMap(
                payments.sumMonthlyRecordedPayments(effectiveFrom, effectiveTo));

        List<MonthlyExpenditurePoint> points = new ArrayList<>();
        YearMonth cursor = startYm;
        while (!cursor.isAfter(endYm)) {
            String key = cursor.toString();
            points.add(new MonthlyExpenditurePoint(
                    key,
                    verifiedByMonth.getOrDefault(key, BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP)),
                    paidByMonth.getOrDefault(key, BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP))));
            cursor = cursor.plusMonths(1);
        }
        return points;
    }

    private Map<String, BigDecimal> toMonthAmountMap(List<Object[]> rows) {
        Map<String, BigDecimal> out = new LinkedHashMap<>();
        if (rows == null) {
            return out;
        }
        for (Object[] row : rows) {
            String month = String.valueOf(row[0]);
            BigDecimal amount = row[1] instanceof BigDecimal bd ? bd : new BigDecimal(row[1].toString());
            out.put(month, amount.setScale(2, RoundingMode.HALF_UP));
        }
        return out;
    }

    private UUID toUuid(Object value) {
        return value instanceof UUID uuid ? uuid : UUID.fromString(value.toString());
    }

    private Instant toInstant(Object value) {
        if (value instanceof Instant instant) {
            return instant;
        }
        if (value instanceof Timestamp ts) {
            return ts.toInstant();
        }
        if (value instanceof OffsetDateTime odt) {
            return odt.toInstant();
        }
        return Instant.parse(value.toString());
    }

    private DateRange resolveRange(LocalDate fromDate, LocalDate toDate) {
        if (fromDate != null && toDate != null && fromDate.isAfter(toDate)) {
            throw new DashboardQueryException("fromDate must not be after toDate");
        }
        Instant from = fromDate == null ? MIN_INSTANT : fromDate.atStartOfDay(ZoneOffset.UTC).toInstant();
        Instant to = toDate == null ? MAX_INSTANT : toDate.plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant();
        return new DateRange(from, to);
    }

    private Pageable limitPageable(int recentLimit, int maxLimit) {
        if (recentLimit < 1 || recentLimit > maxLimit) {
            throw new DashboardQueryException("recentLimit must be between 1 and " + maxLimit);
        }
        return PageRequest.of(0, recentLimit);
    }

    private <E extends Enum<E>> Map<E, Long> toEnumCountMap(Class<E> enumType, List<Object[]> rows) {
        Map<E, Long> counts = new EnumMap<>(enumType);
        for (E constant : enumType.getEnumConstants()) {
            counts.put(constant, 0L);
        }
        for (Object[] row : rows) {
            counts.put(enumType.cast(row[0]), ((Number) row[1]).longValue());
        }
        return counts;
    }

    private Map<String, Long> toStringCountMap(List<Object[]> rows) {
        Map<String, Long> counts = new LinkedHashMap<>();
        for (Object[] row : rows) {
            counts.put((String) row[0], ((Number) row[1]).longValue());
        }
        return counts;
    }

    private long sumCounts(Iterable<Long> counts) {
        long total = 0L;
        for (long count : counts) {
            total += count;
        }
        return total;
    }

    private BigDecimal zeroIfNull(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }

    private record DateRange(Instant from, Instant to) { }
}
