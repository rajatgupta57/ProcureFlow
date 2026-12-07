import { useQuery } from '@tanstack/react-query';
import { CheckCircle2, ClipboardList, Clock, XCircle } from 'lucide-react';
import { useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { DateRangeFilterBar } from '../../components/common/DateRangeFilterBar';
import { MetricCard } from '../../components/common/MetricCard';
import { DashboardErrorState, DashboardLoadingState, EmptyState } from '../../components/common/StatePanels';
import { StatusBadge } from '../../components/common/StatusBadge';
import { formatCurrencyInr, formatDate, formatDateTime } from '../../lib/format';
import { ApiError } from '../../services/apiClient';
import { dashboardService } from '../../services/dashboardService';
import type { DashboardFilterParams } from '../../types/dashboard';

export function ManagerDashboardPage() {
  const navigate = useNavigate();
  const [filters, setFilters] = useState<DashboardFilterParams>({ recentLimit: 5 });

  const query = useQuery({
    queryKey: ['dashboard', 'manager', filters],
    queryFn: () => dashboardService.getManagerDashboard(filters),
  });

  return (
    <div className="space-y-6">
      <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
        <div>
          <h1 className="text-xl font-semibold text-slate-900">Manager Approvals Dashboard</h1>
          <p className="mt-1 text-sm text-slate-600">
            Review pending purchase requests assigned to you and monitor your approval history.
          </p>
        </div>
        <div className="flex items-center gap-2.5">
          <Link
            to="/manager/history"
            className="rounded-lg border border-slate-300 bg-white px-3.5 py-2 text-sm font-medium text-slate-700 hover:bg-slate-50"
          >
            Approval History
          </Link>
          <Link
            to="/manager/approvals"
            className="rounded-lg bg-indigo-600 px-3.5 py-2 text-sm font-medium text-white hover:bg-indigo-700"
          >
            Pending Queue
          </Link>
        </div>
      </div>

      <DateRangeFilterBar filters={filters} onApply={setFilters} />

      {query.isLoading && <DashboardLoadingState label="Loading manager dashboard..." />}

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
              label="Pending Approvals"
              value={query.data.pendingApprovalCount}
              icon={<Clock className="h-4 w-4" />}
            />
            <MetricCard
              label="Total Decisions"
              value={query.data.totalDecisions}
              icon={<ClipboardList className="h-4 w-4" />}
            />
            <MetricCard
              label="Approved"
              value={query.data.decisionCountsByType.APPROVED ?? 0}
              icon={<CheckCircle2 className="h-4 w-4" />}
            />
            <MetricCard
              label="Rejected"
              value={query.data.decisionCountsByType.REJECTED ?? 0}
              hint={
                query.data.teamOpenDiscrepancyCount !== undefined
                  ? `Team Open Discrepancies: ${query.data.teamOpenDiscrepancyCount}`
                  : undefined
              }
              icon={<XCircle className="h-4 w-4" />}
            />
          </div>

          <section className="rounded-xl border border-slate-200 bg-white p-5 shadow-xs">
            <h2 className="text-sm font-semibold text-slate-900">Pending Requests Requiring Attention</h2>
            <div className="mt-4">
              {query.data.pendingRequests.length === 0 ? (
                <EmptyState
                  title="No pending approvals"
                  description="All assigned purchase requests for this period have been reviewed."
                />
              ) : (
                <div className="overflow-x-auto">
                  <table className="min-w-full divide-y divide-slate-200 text-left text-sm">
                    <thead>
                      <tr className="text-xs font-medium tracking-wide text-slate-500 uppercase">
                        <th className="py-2.5 pr-4">Request #</th>
                        <th className="py-2.5 pr-4">Title</th>
                        <th className="py-2.5 pr-4">Requester</th>
                        <th className="py-2.5 pr-4">Vendor</th>
                        <th className="py-2.5 pr-4">Required By</th>
                        <th className="py-2.5 text-right">Estimated</th>
                      </tr>
                    </thead>
                    <tbody className="divide-y divide-slate-100">
                      {query.data.pendingRequests.map((item) => (
                        <tr
                          key={item.requestId}
                          onClick={() => navigate(`/manager/approvals/${item.requestId}`)}
                          className="cursor-pointer hover:bg-slate-50"
                        >
                          <td className="py-3 pr-4 font-mono text-xs font-medium text-indigo-700">
                            <Link
                              to={`/manager/approvals/${item.requestId}`}
                              onClick={(e) => e.stopPropagation()}
                              className="hover:underline"
                            >
                              {item.requestNumber}
                            </Link>
                          </td>
                          <td className="py-3 pr-4 text-slate-800">
                            <Link
                              to={`/manager/approvals/${item.requestId}`}
                              onClick={(e) => e.stopPropagation()}
                              className="hover:underline"
                            >
                              {item.title}
                            </Link>
                          </td>
                          <td className="py-3 pr-4 text-slate-600">{item.requestedByName}</td>
                          <td className="py-3 pr-4 text-slate-600">{item.vendorName}</td>
                          <td className="py-3 pr-4 text-slate-500">{formatDate(item.requiredDate)}</td>
                          <td className="py-3 text-right font-medium text-slate-900">
                            {formatCurrencyInr(item.estimatedAmount)}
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
            <h2 className="text-sm font-semibold text-slate-900">Recent Approval Decisions</h2>
            <div className="mt-4">
              {query.data.recentDecisions.length === 0 ? (
                <EmptyState
                  title="No approval decisions yet"
                  description="Decisions you record on assigned requests will appear here."
                />
              ) : (
                <div className="overflow-x-auto">
                  <table className="min-w-full divide-y divide-slate-200 text-left text-sm">
                    <thead>
                      <tr className="text-xs font-medium tracking-wide text-slate-500 uppercase">
                        <th className="py-2.5 pr-4">Request #</th>
                        <th className="py-2.5 pr-4">Decision</th>
                        <th className="py-2.5 pr-4">Reason</th>
                        <th className="py-2.5">Decided At</th>
                      </tr>
                    </thead>
                    <tbody className="divide-y divide-slate-100">
                      {query.data.recentDecisions.map((d) => (
                        <tr
                          key={d.decisionId}
                          onClick={() => navigate(`/manager/approvals/${d.purchaseRequestId}`)}
                          className="cursor-pointer hover:bg-slate-50"
                        >
                          <td className="py-3 pr-4 font-mono text-xs font-medium text-indigo-700">
                            <Link
                              to={`/manager/approvals/${d.purchaseRequestId}`}
                              onClick={(e) => e.stopPropagation()}
                              className="hover:underline"
                            >
                              {d.requestNumber}
                            </Link>
                          </td>
                          <td className="py-3 pr-4">
                            <StatusBadge status={d.decision} />
                          </td>
                          <td className="py-3 pr-4 text-slate-600">{d.reason || '—'}</td>
                          <td className="py-3 text-slate-500">{formatDateTime(d.decidedAt)}</td>
                        </tr>
                      ))}
                    </tbody>
                  </table>
                </div>
              )}
            </div>
          </section>
        </>
      )}
    </div>
  );
}
