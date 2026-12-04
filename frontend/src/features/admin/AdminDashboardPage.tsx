import { useQuery } from '@tanstack/react-query';
import { Building2, FileText, IndianRupee, Users } from 'lucide-react';
import { useState } from 'react';
import { Link } from 'react-router-dom';
import { AuditActivityTable } from '../../components/common/AuditActivityTable';
import { DateRangeFilterBar } from '../../components/common/DateRangeFilterBar';
import { DiscrepancyStatsPanel } from '../../components/common/DiscrepancyStatsPanel';
import { MetricCard } from '../../components/common/MetricCard';
import { MonthlyExpenditurePanel } from '../../components/common/MonthlyExpenditurePanel';
import { DashboardErrorState, DashboardLoadingState } from '../../components/common/StatePanels';
import { formatCurrencyInr } from '../../lib/format';
import { ApiError } from '../../services/apiClient';
import { dashboardService } from '../../services/dashboardService';
import { EMPLOYEE_ROLES, ROLE_LABELS } from '../../types/auth';
import type { DashboardFilterParams } from '../../types/dashboard';

export function AdminDashboardPage() {
  const [filters, setFilters] = useState<DashboardFilterParams>({ recentLimit: 10 });

  const query = useQuery({
    queryKey: ['dashboard', 'admin', filters],
    queryFn: () => dashboardService.getAdminDashboard(filters),
  });

  return (
    <div className="space-y-6">
      <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
        <div>
          <h1 className="text-xl font-semibold text-slate-900">Admin Organization Overview</h1>
          <p className="mt-1 text-sm text-slate-600">
            Organization-wide user directory, vendor master summary, and procurement metrics.
          </p>
        </div>
        <div className="flex items-center gap-2.5">
          <Link
            to="/admin/users"
            className="rounded-lg border border-slate-300 bg-white px-3.5 py-2 text-sm font-medium text-slate-700 hover:bg-slate-50"
          >
            Manage Users
          </Link>
          <Link
            to="/admin/vendors"
            className="rounded-lg bg-indigo-600 px-3.5 py-2 text-sm font-medium text-white hover:bg-indigo-700"
          >
            Manage Vendors
          </Link>
        </div>
      </div>

      <DateRangeFilterBar filters={filters} onApply={setFilters} />

      {query.isLoading && <DashboardLoadingState label="Loading admin dashboard..." />}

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
              label="Total Users"
              value={query.data.employees.totalUsers}
              hint={`Active: ${query.data.employees.activeUsers} · Inactive: ${query.data.employees.inactiveUsers}`}
              icon={<Users className="h-4 w-4" />}
            />
            <MetricCard
              label="Vendors"
              value={query.data.vendors.totalVendors}
              hint={`Active: ${query.data.vendors.activeVendors} · Inactive: ${query.data.vendors.inactiveVendors}`}
              icon={<Building2 className="h-4 w-4" />}
            />
            <MetricCard
              label="Requests & POs"
              value={`${query.data.purchaseRequests.totalCount} / ${query.data.purchaseOrders.totalCount}`}
              hint={`Ordered: ${formatCurrencyInr(query.data.purchaseOrders.totalOrderedAmount)}`}
              icon={<FileText className="h-4 w-4" />}
            />
            <MetricCard
              label="Recorded Payments"
              value={formatCurrencyInr(query.data.payments.totalRecordedAmount)}
              hint={`Outstanding: ${formatCurrencyInr(query.data.payments.outstandingPayableAmount)}`}
              icon={<IndianRupee className="h-4 w-4" />}
            />
          </div>

          <div className="grid grid-cols-1 gap-6 lg:grid-cols-2">
            <section className="rounded-xl border border-slate-200 bg-white p-5 shadow-xs">
              <h2 className="text-sm font-semibold text-slate-900">Users by Role</h2>
              <div className="mt-4 space-y-2.5">
                {EMPLOYEE_ROLES.map((role) => (
                  <div key={role} className="flex items-center justify-between text-sm">
                    <span className="text-slate-600">{ROLE_LABELS[role]}</span>
                    <span className="font-semibold text-slate-900">
                      {query.data.employees.countsByRole[role] ?? 0}
                    </span>
                  </div>
                ))}
              </div>
            </section>

            <section className="rounded-xl border border-slate-200 bg-white p-5 shadow-xs">
              <h2 className="text-sm font-semibold text-slate-900">Invoice & Payment Status</h2>
              <div className="mt-4 space-y-2.5 text-sm">
                <div className="flex items-center justify-between">
                  <span className="text-slate-600">Total Invoices</span>
                  <span className="font-semibold text-slate-900">{query.data.invoices.totalCount}</span>
                </div>
                <div className="flex items-center justify-between">
                  <span className="text-slate-600">Verified Invoices</span>
                  <span className="font-semibold text-slate-900">
                    {query.data.invoices.countsByStatus.VERIFIED ?? 0}
                  </span>
                </div>
                <div className="flex items-center justify-between">
                  <span className="text-slate-600">Paid Invoices</span>
                  <span className="font-semibold text-slate-900">
                    {query.data.invoices.countsByPaymentStatus.PAID ?? 0}
                  </span>
                </div>
                <div className="flex items-center justify-between">
                  <span className="text-slate-600">Recorded Payments</span>
                  <span className="font-semibold text-slate-900">{query.data.payments.recordedCount}</span>
                </div>
              </div>
            </section>
          </div>

          <MonthlyExpenditurePanel data={query.data.monthlyExpenditure} />

          <DiscrepancyStatsPanel discrepancies={query.data.discrepancies} />

          <section className="rounded-xl border border-slate-200 bg-white p-5 shadow-xs">
            <h2 className="text-sm font-semibold text-slate-900">Recent System Activity</h2>
            <div className="mt-4">
              <AuditActivityTable events={query.data.recentActivity} />
            </div>
          </section>
        </>
      )}
    </div>
  );
}
