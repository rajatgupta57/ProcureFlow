import { useQuery } from '@tanstack/react-query';
import { Activity, FileText, IndianRupee, Shield } from 'lucide-react';
import { useState } from 'react';
import { Link } from 'react-router-dom';
import { AuditActivityTable } from '../../components/common/AuditActivityTable';
import { DateRangeFilterBar } from '../../components/common/DateRangeFilterBar';
import { DiscrepancyStatsPanel } from '../../components/common/DiscrepancyStatsPanel';
import { MetricCard } from '../../components/common/MetricCard';
import { MonthlyExpenditurePanel } from '../../components/common/MonthlyExpenditurePanel';
import { DashboardErrorState, DashboardLoadingState } from '../../components/common/StatePanels';
import { formatCurrencyInr, formatEnumLabel } from '../../lib/format';
import { ApiError } from '../../services/apiClient';
import { dashboardService } from '../../services/dashboardService';
import type { DashboardFilterParams } from '../../types/dashboard';

export function AuditorDashboardPage() {
  const [filters, setFilters] = useState<DashboardFilterParams>({ recentLimit: 10 });

  const query = useQuery({
    queryKey: ['dashboard', 'auditor', filters],
    queryFn: () => dashboardService.getAuditorDashboard(filters),
  });

  return (
    <div className="space-y-6">
      <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
        <div>
          <h1 className="text-xl font-semibold text-slate-900">Auditor Overview</h1>
          <p className="mt-1 text-sm text-slate-600">
            Read-only procurement summary and immutable audit trail overview.
          </p>
        </div>
        <Link
          to="/auditor/audit-events"
          className="rounded-lg bg-indigo-600 px-3.5 py-2 text-sm font-medium text-white hover:bg-indigo-700"
        >
          View Audit Trail
        </Link>
      </div>

      <DateRangeFilterBar filters={filters} onApply={setFilters} />

      {query.isLoading && <DashboardLoadingState label="Loading auditor overview..." />}

      {query.isError && (
        <DashboardErrorState
          message={query.error instanceof ApiError ? query.error.message : 'Failed to load dashboard data.'}
          onRetry={() => query.refetch()}
        />
      )}

      {query.data && (
        <>
          <div className="grid grid-cols-1 gap-4 sm:grid-cols-2 lg:grid-cols-4">
            <MetricCard
              label="Purchase Requests"
              value={query.data.procurementOverview.totalPurchaseRequests}
              hint={`${query.data.procurementOverview.totalPurchaseOrders} POs · ${query.data.procurementOverview.totalInvoices} Invoices`}
              icon={<FileText className="h-4 w-4" />}
            />
            <MetricCard
              label="Total Ordered Amount"
              value={formatCurrencyInr(query.data.procurementOverview.totalOrderedAmount)}
              icon={<IndianRupee className="h-4 w-4" />}
            />
            <MetricCard
              label="Recorded Payments"
              value={formatCurrencyInr(query.data.procurementOverview.totalRecordedPayments)}
              icon={<Shield className="h-4 w-4" />}
            />
            <MetricCard
              label="Audit Events"
              value={query.data.auditSummary.totalEvents}
              icon={<Activity className="h-4 w-4" />}
            />
          </div>

          <div className="grid grid-cols-1 gap-6 lg:grid-cols-2">
            <section className="rounded-xl border border-slate-200 bg-white p-5 shadow-xs">
              <h2 className="text-sm font-semibold text-slate-900">Audit Events by Entity Type</h2>
              <div className="mt-4 space-y-2">
                {Object.entries(query.data.auditSummary.countsByEntityType).length === 0 ? (
                  <p className="text-sm text-slate-500">No audit events recorded for this period.</p>
                ) : (
                  Object.entries(query.data.auditSummary.countsByEntityType).map(([entityType, count]) => (
                    <div key={entityType} className="flex items-center justify-between text-sm">
                      <span className="text-slate-600">{formatEnumLabel(entityType)}</span>
                      <span className="font-semibold text-slate-900">{count}</span>
                    </div>
                  ))
                )}
              </div>
            </section>

            <section className="rounded-xl border border-slate-200 bg-white p-5 shadow-xs">
              <h2 className="text-sm font-semibold text-slate-900">Audit Events by Action</h2>
              <div className="mt-4 space-y-2">
                {Object.entries(query.data.auditSummary.countsByAction).length === 0 ? (
                  <p className="text-sm text-slate-500">No audit actions recorded for this period.</p>
                ) : (
                  Object.entries(query.data.auditSummary.countsByAction).map(([action, count]) => (
                    <div key={action} className="flex items-center justify-between text-sm">
                      <span className="text-slate-600">{formatEnumLabel(action)}</span>
                      <span className="font-semibold text-slate-900">{count}</span>
                    </div>
                  ))
                )}
              </div>
            </section>
          </div>

          <MonthlyExpenditurePanel data={query.data.monthlyExpenditure} />

          <DiscrepancyStatsPanel discrepancies={query.data.discrepancies} />

          <section className="rounded-xl border border-slate-200 bg-white p-5 shadow-xs">
            <h2 className="text-sm font-semibold text-slate-900">Recent Audit Events</h2>
            <div className="mt-4">
              <AuditActivityTable events={query.data.recentAuditEvents} />
            </div>
          </section>
        </>
      )}
    </div>
  );
}
