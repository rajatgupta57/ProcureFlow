import { useQuery } from '@tanstack/react-query';
import { CheckCircle2, Clock, FileText, IndianRupee, Plus } from 'lucide-react';
import { useState } from 'react';
import { Link } from 'react-router-dom';
import { AuditActivityTable } from '../../components/common/AuditActivityTable';
import { DateRangeFilterBar } from '../../components/common/DateRangeFilterBar';
import { MetricCard } from '../../components/common/MetricCard';
import { DashboardErrorState, DashboardLoadingState, EmptyState } from '../../components/common/StatePanels';
import { StatusBadge } from '../../components/common/StatusBadge';
import { formatCurrencyInr, formatDate } from '../../lib/format';
import { ApiError } from '../../services/apiClient';
import { dashboardService } from '../../services/dashboardService';
import type { DashboardFilterParams } from '../../types/dashboard';

export function EmployeeDashboardPage() {
  const [filters, setFilters] = useState<DashboardFilterParams>({ recentLimit: 5 });

  const query = useQuery({
    queryKey: ['dashboard', 'employee', filters],
    queryFn: () => dashboardService.getEmployeeDashboard(filters),
  });

  return (
    <div className="space-y-6">
      <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
        <div>
          <h1 className="text-xl font-semibold text-slate-900">Employee Dashboard</h1>
          <p className="mt-1 text-sm text-slate-600">
            Track your submitted purchase requests and recent approval activity.
          </p>
        </div>
        <div className="flex items-center gap-2.5">
          <Link
            to="/employee/purchase-requests"
            className="rounded-lg border border-slate-300 bg-white px-3.5 py-2 text-sm font-medium text-slate-700 hover:bg-slate-50"
          >
            View All Requests
          </Link>
          <Link
            to="/employee/purchase-requests/new"
            className="inline-flex items-center gap-1.5 rounded-lg bg-indigo-600 px-3.5 py-2 text-sm font-medium text-white hover:bg-indigo-700"
          >
            <Plus className="h-4 w-4" aria-hidden="true" />
            New Request
          </Link>
        </div>
      </div>

      <DateRangeFilterBar filters={filters} onApply={setFilters} />

      {query.isLoading && <DashboardLoadingState label="Loading employee dashboard..." />}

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
              label="Total Requests"
              value={query.data.totalRequests}
              icon={<FileText className="h-4 w-4" />}
            />
            <MetricCard
              label="Pending Approval"
              value={query.data.countsByStatus.PENDING_APPROVAL ?? 0}
              icon={<Clock className="h-4 w-4" />}
            />
            <MetricCard
              label="Approved"
              value={query.data.countsByStatus.APPROVED ?? 0}
              hint={`Rejected: ${query.data.countsByStatus.REJECTED ?? 0} · Cancelled: ${query.data.countsByStatus.CANCELLED ?? 0}`}
              icon={<CheckCircle2 className="h-4 w-4" />}
            />
            <MetricCard
              label="Estimated Spend"
              value={formatCurrencyInr(query.data.totalEstimatedAmount)}
              hint={
                query.data.openDiscrepancyCount !== undefined
                  ? `Open Invoice Discrepancies: ${query.data.openDiscrepancyCount}`
                  : undefined
              }
              icon={<IndianRupee className="h-4 w-4" />}
            />
          </div>

          <section className="rounded-xl border border-slate-200 bg-white p-5 shadow-xs">
            <h2 className="text-sm font-semibold text-slate-900">Recent Purchase Requests</h2>
            <div className="mt-4">
              {query.data.recentRequests.length === 0 ? (
                <EmptyState
                  title="No purchase requests found"
                  description="Your purchase requests matching the selected date range will appear here."
                />
              ) : (
                <div className="overflow-x-auto">
                  <table className="min-w-full divide-y divide-slate-200 text-left text-sm">
                    <thead>
                      <tr className="text-xs font-medium tracking-wide text-slate-500 uppercase">
                        <th className="py-2.5 pr-4">Request #</th>
                        <th className="py-2.5 pr-4">Title</th>
                        <th className="py-2.5 pr-4">Vendor</th>
                        <th className="py-2.5 pr-4">Status</th>
                        <th className="py-2.5 pr-4">Required By</th>
                        <th className="py-2.5 text-right">Estimated</th>
                      </tr>
                    </thead>
                    <tbody className="divide-y divide-slate-100">
                      {query.data.recentRequests.map((req) => (
                        <tr key={req.id} className="hover:bg-slate-50">
                          <td className="py-3 pr-4 font-mono text-xs font-medium text-indigo-700">
                            <Link to={`/employee/purchase-requests/${req.id}`} className="hover:underline">
                              {req.requestNumber}
                            </Link>
                          </td>
                          <td className="py-3 pr-4 text-slate-800">
                            <Link to={`/employee/purchase-requests/${req.id}`} className="hover:underline">
                              {req.title}
                            </Link>
                          </td>
                          <td className="py-3 pr-4 text-slate-600">{req.vendorName}</td>
                          <td className="py-3 pr-4">
                            <StatusBadge status={req.status} />
                          </td>
                          <td className="py-3 pr-4 text-slate-500">{formatDate(req.requiredDate)}</td>
                          <td className="py-3 text-right font-medium text-slate-900">
                            {formatCurrencyInr(req.estimatedAmount)}
                          </td>
                        </tr>
                      ))}
                    </tbody>
                  </table>
                </div>
              )}
            </div>
          </section>

          <section className="rounded-xl border border-slate-200 bg-white p-5 shadow-xs">
            <h2 className="text-sm font-semibold text-slate-900">Recent Request Activity</h2>
            <div className="mt-4">
              <AuditActivityTable events={query.data.recentActivity} />
            </div>
          </section>
        </>
      )}
    </div>
  );
}
