import { useQuery } from '@tanstack/react-query';
import { CheckCircle2, ChevronLeft, ChevronRight } from 'lucide-react';
import { useState } from 'react';
import { Link, useLocation } from 'react-router-dom';
import { DashboardErrorState, DashboardLoadingState, EmptyState } from '../../components/common/StatePanels';
import { StatusBadge } from '../../components/common/StatusBadge';
import { useAuth } from '../../hooks/useAuth';
import { formatCurrencyInr, formatDate } from '../../lib/format';
import { ApiError } from '../../services/apiClient';
import { managerApprovalService } from '../../services/managerApprovalService';

const PAGE_SIZE = 10;

export function PendingApprovalsPage() {
  const { user } = useAuth();
  const location = useLocation();
  const [page, setPage] = useState(0);
  const decisionMessage = (location.state as { decisionMessage?: string } | null)?.decisionMessage ?? null;

  const query = useQuery({
    queryKey: ['manager-approvals', 'pending', user?.id, page],
    queryFn: () => managerApprovalService.listPending(user!.id, page, PAGE_SIZE),
    enabled: Boolean(user?.id),
  });

  return (
    <div className="space-y-6">
      <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
        <div>
          <h1 className="text-xl font-semibold text-slate-900">Pending Approvals</h1>
          <p className="mt-1 text-sm text-slate-600">
            Purchase requests assigned to you awaiting a decision.
          </p>
        </div>
        <Link
          to="/manager/history"
          className="rounded-lg border border-slate-300 bg-white px-3.5 py-2 text-sm font-medium text-slate-700 hover:bg-slate-50"
        >
          View Approval History
        </Link>
      </div>

      {decisionMessage && (
        <div
          role="status"
          className="flex items-center gap-2 rounded-xl border border-emerald-200 bg-emerald-50 p-4 text-sm text-emerald-800"
        >
          <CheckCircle2 className="h-4 w-4 shrink-0 text-emerald-600" aria-hidden="true" />
          <span>{decisionMessage}</span>
        </div>
      )}

      {query.isLoading && <DashboardLoadingState label="Loading pending approvals..." />}

      {query.isError && (
        <DashboardErrorState
          title="Unable to load pending approvals"
          message={query.error instanceof ApiError ? query.error.message : 'Failed to load pending approvals.'}
          onRetry={() => query.refetch()}
        />
      )}

      {query.data && (
        <section className="rounded-xl border border-slate-200 bg-white p-5 shadow-xs">
          {query.data.content.length === 0 ? (
            <EmptyState
              title="No pending approvals"
              description="All purchase requests assigned to you have been reviewed."
            />
          ) : (
            <>
              <div className="overflow-x-auto">
                <table className="min-w-full divide-y divide-slate-200 text-left text-sm">
                  <thead>
                    <tr className="text-xs font-medium tracking-wide text-slate-500 uppercase">
                      <th className="py-2.5 pr-4">Request #</th>
                      <th className="py-2.5 pr-4">Title</th>
                      <th className="py-2.5 pr-4">Status</th>
                      <th className="py-2.5 pr-4">Required By</th>
                      <th className="py-2.5 pr-4 text-right">Items</th>
                      <th className="py-2.5 pr-4 text-right">Estimated</th>
                      <th className="py-2.5 text-right">Action</th>
                    </tr>
                  </thead>
                  <tbody className="divide-y divide-slate-100">
                    {query.data.content.map((req) => (
                      <tr key={req.id} className="hover:bg-slate-50">
                        <td className="py-3 pr-4 font-mono text-xs font-medium text-indigo-700">
                          <Link to={`/manager/approvals/${req.id}`} className="hover:underline">
                            {req.requestNumber}
                          </Link>
                        </td>
                        <td className="py-3 pr-4 font-medium text-slate-900">{req.title}</td>
                        <td className="py-3 pr-4">
                          <StatusBadge status={req.status} />
                        </td>
                        <td className="py-3 pr-4 text-slate-600">{formatDate(req.requiredDate)}</td>
                        <td className="py-3 pr-4 text-right text-slate-600">{req.items.length}</td>
                        <td className="py-3 pr-4 text-right font-medium text-slate-900">
                          {formatCurrencyInr(req.estimatedAmount)}
                        </td>
                        <td className="py-3 text-right">
                          <Link
                            to={`/manager/approvals/${req.id}`}
                            className="rounded-lg bg-indigo-600 px-3 py-1.5 text-xs font-medium text-white hover:bg-indigo-700"
                          >
                            Review
                          </Link>
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>

              <div className="mt-4 flex flex-col items-center justify-between gap-3 border-t border-slate-100 pt-4 text-xs text-slate-600 sm:flex-row">
                <span>
                  Page {query.data.page + 1} of {Math.max(1, query.data.totalPages)} ({query.data.totalElements}{' '}
                  total)
                </span>
                <div className="flex items-center gap-2">
                  <button
                    type="button"
                    disabled={page === 0}
                    onClick={() => setPage((p) => Math.max(0, p - 1))}
                    className="inline-flex items-center gap-1 rounded-lg border border-slate-300 bg-white px-3 py-1.5 font-medium text-slate-700 hover:bg-slate-50 disabled:cursor-not-allowed disabled:opacity-50"
                  >
                    <ChevronLeft className="h-3.5 w-3.5" aria-hidden="true" />
                    Previous
                  </button>
                  <button
                    type="button"
                    disabled={query.data.last}
                    onClick={() => setPage((p) => p + 1)}
                    className="inline-flex items-center gap-1 rounded-lg border border-slate-300 bg-white px-3 py-1.5 font-medium text-slate-700 hover:bg-slate-50 disabled:cursor-not-allowed disabled:opacity-50"
                  >
                    Next
                    <ChevronRight className="h-3.5 w-3.5" aria-hidden="true" />
                  </button>
                </div>
              </div>
            </>
          )}
        </section>
      )}
    </div>
  );
}
