import { useQuery } from '@tanstack/react-query';
import { ChevronLeft, ChevronRight, Plus } from 'lucide-react';
import { useState } from 'react';
import { Link } from 'react-router-dom';
import { DashboardErrorState, DashboardLoadingState, EmptyState } from '../../components/common/StatePanels';
import { StatusBadge } from '../../components/common/StatusBadge';
import { useAuth } from '../../hooks/useAuth';
import { formatCurrencyInr, formatDate } from '../../lib/format';
import { ApiError } from '../../services/apiClient';
import { purchaseRequestService } from '../../services/purchaseRequestService';

const PAGE_SIZE = 10;

export function PurchaseRequestsListPage() {
  const { user } = useAuth();
  const [page, setPage] = useState(0);

  const query = useQuery({
    queryKey: ['purchase-requests', 'list', user?.id, page],
    queryFn: () => purchaseRequestService.list(user!.id, page, PAGE_SIZE),
    enabled: Boolean(user?.id),
  });

  return (
    <div className="space-y-6">
      <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
        <div>
          <h1 className="text-xl font-semibold text-slate-900">Purchase Requests</h1>
          <p className="mt-1 text-sm text-slate-600">
            View and track all purchase requests you have submitted.
          </p>
        </div>
        <Link
          to="/employee/purchase-requests/new"
          className="inline-flex items-center justify-center gap-1.5 rounded-lg bg-indigo-600 px-4 py-2 text-sm font-medium text-white transition hover:bg-indigo-700"
        >
          <Plus className="h-4 w-4" aria-hidden="true" />
          <span>New Purchase Request</span>
        </Link>
      </div>

      {query.isLoading && <DashboardLoadingState label="Loading purchase requests..." />}

      {query.isError && (
        <DashboardErrorState
          title="Unable to load purchase requests"
          message={query.error instanceof ApiError ? query.error.message : 'Failed to load purchase requests.'}
          onRetry={() => query.refetch()}
        />
      )}

      {query.data && (
        <section className="rounded-xl border border-slate-200 bg-white p-5 shadow-xs">
          {query.data.content.length === 0 ? (
            <EmptyState
              title="No purchase requests yet"
              description="Create your first purchase request to route it to your assigned manager."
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
                      <th className="py-2.5 pr-4">Created</th>
                      <th className="py-2.5 pr-4 text-right">Items</th>
                      <th className="py-2.5 text-right">Estimated</th>
                    </tr>
                  </thead>
                  <tbody className="divide-y divide-slate-100">
                    {query.data.content.map((req) => (
                      <tr key={req.id} className="hover:bg-slate-50">
                        <td className="py-3 pr-4 font-mono text-xs font-medium text-indigo-700">
                          <Link to={`/employee/purchase-requests/${req.id}`} className="hover:underline">
                            {req.requestNumber}
                          </Link>
                        </td>
                        <td className="py-3 pr-4 font-medium text-slate-900">
                          <Link to={`/employee/purchase-requests/${req.id}`} className="hover:underline">
                            {req.title}
                          </Link>
                        </td>
                        <td className="py-3 pr-4">
                          <StatusBadge status={req.status} />
                        </td>
                        <td className="py-3 pr-4 text-slate-600">{formatDate(req.requiredDate)}</td>
                        <td className="py-3 pr-4 text-slate-500">{formatDate(req.createdAt)}</td>
                        <td className="py-3 pr-4 text-right text-slate-600">{req.items.length}</td>
                        <td className="py-3 text-right font-medium text-slate-900">
                          {formatCurrencyInr(req.estimatedAmount)}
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
