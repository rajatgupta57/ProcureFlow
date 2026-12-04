import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { AlertCircle, ArrowLeft, Ban, CheckCircle2, ChevronLeft, ChevronRight, Pencil } from 'lucide-react';
import { useState } from 'react';
import { Link, useLocation, useParams } from 'react-router-dom';
import { AuditActivityTable } from '../../components/common/AuditActivityTable';
import { DashboardErrorState, DashboardLoadingState } from '../../components/common/StatePanels';
import { StatusBadge } from '../../components/common/StatusBadge';
import { useAuth } from '../../hooks/useAuth';
import { formatCurrencyInr, formatDate, formatDateTime } from '../../lib/format';
import { ApiError } from '../../services/apiClient';
import { purchaseRequestService } from '../../services/purchaseRequestService';

export function PurchaseRequestDetailsPage() {
  const { requestId } = useParams<{ requestId: string }>();
  const { user } = useAuth();
  const location = useLocation();
  const queryClient = useQueryClient();

  const initialNotice = (location.state as { createdMessage?: string } | null)?.createdMessage ?? null;
  const [actionSuccess, setActionSuccess] = useState<string | null>(initialNotice);
  const [confirmingCancel, setConfirmingCancel] = useState(false);
  const [activityPage, setActivityPage] = useState(0);

  const requestQuery = useQuery({
    queryKey: ['purchase-requests', 'detail', user?.id, requestId],
    queryFn: () => purchaseRequestService.getById(user!.id, requestId!),
    enabled: Boolean(user?.id && requestId),
  });

  const activityQuery = useQuery({
    queryKey: ['purchase-requests', 'activity', user?.id, requestId, activityPage],
    queryFn: () => purchaseRequestService.getActivity(user!.id, requestId!, activityPage, 20),
    enabled: Boolean(user?.id && requestId),
  });

  const cancelMutation = useMutation({
    mutationFn: () => purchaseRequestService.cancel(user!.id, requestId!),
    onSuccess: (updated) => {
      setConfirmingCancel(false);
      setActionSuccess(`Purchase request ${updated.requestNumber} was cancelled.`);
      queryClient.setQueryData(['purchase-requests', 'detail', user?.id, requestId], updated);
      queryClient.invalidateQueries({ queryKey: ['purchase-requests', 'list'] });
      queryClient.invalidateQueries({ queryKey: ['purchase-requests', 'activity', user?.id, requestId] });
      queryClient.invalidateQueries({ queryKey: ['dashboard', 'employee'] });
    },
  });

  const matchingEvents = activityQuery.data?.items ?? [];

  return (
    <div className="space-y-6">
      <Link
        to="/employee/purchase-requests"
        className="inline-flex items-center gap-1 text-xs font-medium text-slate-600 hover:text-slate-900"
      >
        <ArrowLeft className="h-3.5 w-3.5" aria-hidden="true" />
        Back to purchase requests
      </Link>

      {actionSuccess && (
        <div
          role="status"
          className="flex items-center gap-2 rounded-xl border border-emerald-200 bg-emerald-50 p-4 text-sm text-emerald-800"
        >
          <CheckCircle2 className="h-4 w-4 shrink-0 text-emerald-600" aria-hidden="true" />
          <span>{actionSuccess}</span>
        </div>
      )}

      {cancelMutation.isError && (
        <div
          role="alert"
          className="flex items-center gap-2 rounded-xl border border-red-200 bg-red-50 p-4 text-sm text-red-700"
        >
          <AlertCircle className="h-4 w-4 shrink-0" aria-hidden="true" />
          <span>
            {cancelMutation.error instanceof ApiError
              ? cancelMutation.error.message
              : 'Unable to cancel this purchase request.'}
          </span>
        </div>
      )}

      {requestQuery.isLoading && <DashboardLoadingState label="Loading purchase request..." />}

      {requestQuery.isError && (
        <DashboardErrorState
          title="Unable to load purchase request"
          message={
            requestQuery.error instanceof ApiError
              ? requestQuery.error.message
              : 'Failed to load purchase request details.'
          }
          onRetry={() => requestQuery.refetch()}
        />
      )}

      {requestQuery.data && (
        <>
          <section className="rounded-xl border border-slate-200 bg-white p-6 shadow-xs">
            <div className="flex flex-col gap-4 sm:flex-row sm:items-start sm:justify-between">
              <div>
                <div className="flex flex-wrap items-center gap-3">
                  <h1 className="text-xl font-semibold text-slate-900">{requestQuery.data.title}</h1>
                  <StatusBadge status={requestQuery.data.status} />
                </div>
                <p className="mt-1 font-mono text-xs text-slate-500">{requestQuery.data.requestNumber}</p>
              </div>

              {requestQuery.data.status === 'PENDING_APPROVAL' && (
                <div className="flex items-center gap-2">
                  {!confirmingCancel && (
                    <Link
                      to={`/employee/purchase-requests/${requestQuery.data.id}/edit`}
                      className="inline-flex items-center gap-1.5 rounded-lg border border-slate-300 bg-white px-3 py-1.5 text-xs font-medium text-slate-700 hover:bg-slate-50"
                    >
                      <Pencil className="h-3.5 w-3.5" aria-hidden="true" />
                      Edit Request
                    </Link>
                  )}
                  {confirmingCancel ? (
                    <>
                      <button
                        type="button"
                        disabled={cancelMutation.isPending}
                        onClick={() => cancelMutation.mutate()}
                        className="rounded-lg bg-red-600 px-3 py-1.5 text-xs font-medium text-white hover:bg-red-700 disabled:opacity-60"
                      >
                        {cancelMutation.isPending ? 'Cancelling...' : 'Confirm Cancel'}
                      </button>
                      <button
                        type="button"
                        disabled={cancelMutation.isPending}
                        onClick={() => setConfirmingCancel(false)}
                        className="rounded-lg border border-slate-300 bg-white px-3 py-1.5 text-xs font-medium text-slate-700 hover:bg-slate-50"
                      >
                        Keep Request
                      </button>
                    </>
                  ) : (
                    <button
                      type="button"
                      onClick={() => setConfirmingCancel(true)}
                      className="inline-flex items-center gap-1.5 rounded-lg border border-red-300 bg-white px-3 py-1.5 text-xs font-medium text-red-700 hover:bg-red-50"
                    >
                      <Ban className="h-3.5 w-3.5" aria-hidden="true" />
                      Cancel Request
                    </button>
                  )}
                </div>
              )}
            </div>

            <p className="mt-4 text-sm text-slate-700">{requestQuery.data.description}</p>

            <dl className="mt-6 grid grid-cols-1 gap-4 border-t border-slate-100 pt-5 text-sm sm:grid-cols-2 lg:grid-cols-4">
              <div>
                <dt className="text-xs font-medium text-slate-500">Estimated Total</dt>
                <dd className="mt-1 font-semibold text-slate-900">
                  {formatCurrencyInr(requestQuery.data.estimatedAmount)}
                </dd>
              </div>
              <div>
                <dt className="text-xs font-medium text-slate-500">Required By</dt>
                <dd className="mt-1 text-slate-800">{formatDate(requestQuery.data.requiredDate)}</dd>
              </div>
              <div>
                <dt className="text-xs font-medium text-slate-500">Assigned Manager</dt>
                <dd className="mt-1 text-slate-800">
                  {requestQuery.data.assignedManagerName || requestQuery.data.assignedManagerId}
                </dd>
              </div>
              <div>
                <dt className="text-xs font-medium text-slate-500">Vendor</dt>
                <dd className="mt-1 text-slate-800">
                  {requestQuery.data.vendorName || requestQuery.data.vendorId}
                </dd>
              </div>
              <div>
                <dt className="text-xs font-medium text-slate-500">Submitted / Updated</dt>
                <dd className="mt-1 text-xs text-slate-600">
                  {formatDateTime(requestQuery.data.createdAt)}
                </dd>
              </div>
            </dl>
          </section>

          <section className="rounded-xl border border-slate-200 bg-white p-6 shadow-xs">
            <h2 className="text-sm font-semibold text-slate-900">Line Items</h2>
            <div className="mt-4 overflow-x-auto">
              <table className="min-w-full divide-y divide-slate-200 text-left text-sm">
                <thead>
                  <tr className="text-xs font-medium tracking-wide text-slate-500 uppercase">
                    <th className="py-2.5 pr-4">Item</th>
                    <th className="py-2.5 pr-4">Description</th>
                    <th className="py-2.5 pr-4 text-right">Qty</th>
                    <th className="py-2.5 pr-4 text-right">Unit Price</th>
                    <th className="py-2.5 text-right">Line Total</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-100">
                  {requestQuery.data.items.map((item) => (
                    <tr key={item.id}>
                      <td className="py-3 pr-4 font-medium text-slate-900">{item.itemName}</td>
                      <td className="py-3 pr-4 text-slate-600">{item.description || '—'}</td>
                      <td className="py-3 pr-4 text-right text-slate-700">{item.quantity}</td>
                      <td className="py-3 pr-4 text-right text-slate-700">
                        {formatCurrencyInr(item.estimatedUnitPrice)}
                      </td>
                      <td className="py-3 text-right font-medium text-slate-900">
                        {formatCurrencyInr(item.estimatedLineTotal)}
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          </section>

          <section className="rounded-xl border border-slate-200 bg-white p-6 shadow-xs">
            <h2 className="text-sm font-semibold text-slate-900">Request Activity & Status History</h2>
            <div className="mt-4">
              {activityQuery.isLoading ? (
                <p role="status" className="text-xs text-slate-500">
                  Loading request activity...
                </p>
              ) : activityQuery.isError ? (
                <div
                  role="alert"
                  className="flex flex-wrap items-center justify-between gap-2 rounded-lg border border-red-200 bg-red-50 p-3 text-xs text-red-700"
                >
                  <span>
                    {activityQuery.error instanceof ApiError
                      ? activityQuery.error.message
                      : 'Unable to load request activity.'}
                  </span>
                  <button
                    type="button"
                    onClick={() => activityQuery.refetch()}
                    className="rounded border border-red-300 bg-white px-2.5 py-1 font-medium text-red-700 hover:bg-red-50"
                  >
                    Retry
                  </button>
                </div>
              ) : (
                <>
                  <AuditActivityTable
                    events={matchingEvents}
                    emptyTitle="No recorded activity events"
                    emptyDescription="Status transitions and manager approval events for this request will appear here."
                  />
                  {activityQuery.data && activityQuery.data.totalPages > 1 && (
                    <div className="mt-4 flex items-center justify-between border-t border-slate-100 pt-3 text-xs text-slate-600">
                      <span>
                        Page {activityQuery.data.page + 1} of {activityQuery.data.totalPages} (
                        {activityQuery.data.totalElements} events)
                      </span>
                      <div className="flex items-center gap-2">
                        <button
                          type="button"
                          disabled={activityPage === 0}
                          onClick={() => setActivityPage((p) => Math.max(0, p - 1))}
                          className="inline-flex items-center gap-1 rounded-lg border border-slate-300 bg-white px-2.5 py-1 font-medium text-slate-700 hover:bg-slate-50 disabled:opacity-50"
                        >
                          <ChevronLeft className="h-3.5 w-3.5" aria-hidden="true" />
                          Previous
                        </button>
                        <button
                          type="button"
                          disabled={activityQuery.data.last}
                          onClick={() => setActivityPage((p) => p + 1)}
                          className="inline-flex items-center gap-1 rounded-lg border border-slate-300 bg-white px-2.5 py-1 font-medium text-slate-700 hover:bg-slate-50 disabled:opacity-50"
                        >
                          Next
                          <ChevronRight className="h-3.5 w-3.5" aria-hidden="true" />
                        </button>
                      </div>
                    </div>
                  )}
                </>
              )}
            </div>
          </section>
        </>
      )}
    </div>
  );
}
