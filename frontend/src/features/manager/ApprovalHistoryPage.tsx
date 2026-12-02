import { useQuery } from '@tanstack/react-query';
import { ChevronLeft, ChevronRight } from 'lucide-react';
import { useState } from 'react';
import { Link } from 'react-router-dom';
import { DashboardErrorState, DashboardLoadingState, EmptyState } from '../../components/common/StatePanels';
import { StatusBadge } from '../../components/common/StatusBadge';
import { useAuth } from '../../hooks/useAuth';
import { formatDateTime } from '../../lib/format';
import { ApiError } from '../../services/apiClient';
import { managerApprovalService } from '../../services/managerApprovalService';

const PAGE_SIZE = 10;

export function ApprovalHistoryPage() {
  const { user } = useAuth();
  const [page, setPage] = useState(0);

  const query = useQuery({
    queryKey: ['manager-approval-history', user?.id, page],
    queryFn: () => managerApprovalService.history(user!.id, page, PAGE_SIZE),
    enabled: Boolean(user?.id),
  });

  return (
    <div className="space-y-6">
      <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
        <div>
          <h1 className="text-xl font-semibold text-slate-900">Approval History</h1>
          <p className="mt-1 text-sm text-slate-600">
            Audit trail of purchase request decisions you have recorded.
          </p>
        </div>
        <Link
          to="/manager/approvals"
          className="rounded-lg bg-indigo-600 px-3.5 py-2 text-sm font-medium text-white hover:bg-indigo-700"
        >
          Pending Queue
        </Link>
      </div>

      {query.isLoading && <DashboardLoadingState label="Loading approval history..." />}

      {query.isError && (
        <DashboardErrorState
          title="Unable to load approval history"
          message={query.error instanceof ApiError ? query.error.message : 'Failed to load approval history.'}
          onRetry={() => query.refetch()}
        />
      )}

      {query.data && (
        <section className="rounded-xl border border-slate-200 bg-white p-5 shadow-xs">
          {query.data.content.length === 0 ? (
            <EmptyState
              title="No approval decisions yet"
              description="Approved and rejected purchase requests will appear here."
            />
          ) : (
            <>
              <div className="overflow-x-auto">
                <table className="min-w-full divide-y divide-slate-200 text-left text-sm">
                  <thead>
                    <tr className="text-xs font-medium tracking-wide text-slate-500 uppercase">
                      <th className="py-2.5 pr-4">Request #</th>
                      <th className="py-2.5 pr-4">Decision</th>
                      <th className="py-2.5 pr-4">Reason / Remarks</th>
                      <th className="py-2.5">Decided At</th>
                    </tr>
                  </thead>
                  <tbody className="divide-y divide-slate-100">
                    {query.data.content.map((item) => (
                      <tr key={item.id}>
                        <td className="py-3 pr-4 font-mono text-xs font-medium text-slate-900">
                          {item.requestNumber}
                        </td>
                        <td className="py-3 pr-4">
                          <StatusBadge status={item.decision} />
                        </td>
                        <td className="py-3 pr-4 text-slate-600">{item.reason || '—'}</td>
                        <td className="py-3 text-slate-500">{formatDateTime(item.decidedAt)}</td>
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
