import { zodResolver } from '@hookform/resolvers/zod';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { AlertCircle, ArrowLeft, CheckCircle2, XCircle } from 'lucide-react';
import { useState } from 'react';
import { useForm } from 'react-hook-form';
import { Link, useNavigate, useParams } from 'react-router-dom';
import { z } from 'zod';
import { DashboardErrorState, DashboardLoadingState } from '../../components/common/StatePanels';
import { StatusBadge } from '../../components/common/StatusBadge';
import { useAuth } from '../../hooks/useAuth';
import { formatCurrencyInr, formatDate, formatDateTime } from '../../lib/format';
import { ApiError } from '../../services/apiClient';
import { managerApprovalService } from '../../services/managerApprovalService';

const rejectSchema = z.object({
  reason: z.string().trim().min(1, 'A rejection reason is required').max(2000, 'Max 2000 characters'),
});

type RejectFormValues = z.infer<typeof rejectSchema>;

export function ApprovalReviewPage() {
  const { requestId } = useParams<{ requestId: string }>();
  const { user } = useAuth();
  const navigate = useNavigate();
  const queryClient = useQueryClient();

  const [dialogMode, setDialogMode] = useState<'approve' | 'reject' | null>(null);
  const [approvalRemarks, setApprovalRemarks] = useState('');

  const requestQuery = useQuery({
    queryKey: ['manager-approvals', 'detail', user?.id, requestId],
    queryFn: () => managerApprovalService.getPending(user!.id, requestId!),
    enabled: Boolean(user?.id && requestId),
  });

  const {
    register,
    handleSubmit,
    reset: resetRejectForm,
    formState: { errors },
  } = useForm<RejectFormValues>({
    resolver: zodResolver(rejectSchema),
    defaultValues: { reason: '' },
  });

  const invalidateApprovalQueries = () => {
    queryClient.invalidateQueries({ queryKey: ['manager-approvals'] });
    queryClient.invalidateQueries({ queryKey: ['manager-approval-history'] });
    queryClient.invalidateQueries({ queryKey: ['dashboard', 'manager'] });
  };

  const approveMutation = useMutation({
    mutationFn: () =>
      managerApprovalService.approve(
        user!.id,
        requestId!,
        approvalRemarks.trim() ? approvalRemarks.trim() : undefined,
      ),
    onSuccess: (decision) => {
      invalidateApprovalQueries();
      navigate('/manager/approvals', {
        replace: true,
        state: { decisionMessage: `Request ${decision.requestNumber} approved.` },
      });
    },
  });

  const rejectMutation = useMutation({
    mutationFn: (values: RejectFormValues) =>
      managerApprovalService.reject(user!.id, requestId!, { reason: values.reason.trim() }),
    onSuccess: (decision) => {
      invalidateApprovalQueries();
      navigate('/manager/approvals', {
        replace: true,
        state: { decisionMessage: `Request ${decision.requestNumber} rejected.` },
      });
    },
  });

  const isMutating = approveMutation.isPending || rejectMutation.isPending;
  const actionError = approveMutation.error ?? rejectMutation.error;

  return (
    <div className="space-y-6">
      <Link
        to="/manager/approvals"
        className="inline-flex items-center gap-1 text-xs font-medium text-slate-600 hover:text-slate-900"
      >
        <ArrowLeft className="h-3.5 w-3.5" aria-hidden="true" />
        Back to pending approvals
      </Link>

      {actionError && (
        <div
          role="alert"
          className="flex items-center gap-2 rounded-xl border border-red-200 bg-red-50 p-4 text-sm text-red-700"
        >
          <AlertCircle className="h-4 w-4 shrink-0" aria-hidden="true" />
          <span>{actionError instanceof ApiError ? actionError.message : 'Unable to record decision.'}</span>
        </div>
      )}

      {requestQuery.isLoading && <DashboardLoadingState label="Loading purchase request..." />}

      {requestQuery.isError && (
        <DashboardErrorState
          title="Unable to load purchase request"
          message={
            requestQuery.error instanceof ApiError
              ? requestQuery.error.message
              : 'Failed to load purchase request for review.'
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
                <div className="flex items-center gap-2.5">
                  <button
                    type="button"
                    disabled={isMutating}
                    onClick={() => {
                      resetRejectForm();
                      setDialogMode('reject');
                    }}
                    className="inline-flex items-center gap-1.5 rounded-lg border border-red-300 bg-white px-3.5 py-2 text-xs font-medium text-red-700 hover:bg-red-50 disabled:opacity-50"
                  >
                    <XCircle className="h-4 w-4" aria-hidden="true" />
                    Reject
                  </button>
                  <button
                    type="button"
                    disabled={isMutating}
                    onClick={() => setDialogMode('approve')}
                    className="inline-flex items-center gap-1.5 rounded-lg bg-emerald-600 px-3.5 py-2 text-xs font-medium text-white hover:bg-emerald-700 disabled:opacity-50"
                  >
                    <CheckCircle2 className="h-4 w-4" aria-hidden="true" />
                    Approve
                  </button>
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
                <dt className="text-xs font-medium text-slate-500">Requested By ID</dt>
                <dd className="mt-1 truncate font-mono text-xs text-slate-700">
                  {requestQuery.data.requestedById}
                </dd>
              </div>
              <div>
                <dt className="text-xs font-medium text-slate-500">Submitted At</dt>
                <dd className="mt-1 text-xs text-slate-600">{formatDateTime(requestQuery.data.createdAt)}</dd>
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
        </>
      )}

      {/* Approve confirmation dialog */}
      {dialogMode === 'approve' && requestQuery.data && (
        <div
          className="fixed inset-0 z-50 flex items-center justify-center bg-slate-900/40 p-4"
          role="dialog"
          aria-modal="true"
          aria-labelledby="approve-dialog-title"
        >
          <div className="w-full max-w-md rounded-xl border border-slate-200 bg-white p-6 shadow-lg">
            <h2 id="approve-dialog-title" className="text-base font-semibold text-slate-900">
              Confirm Approval
            </h2>
            <p className="mt-2 text-sm text-slate-600">
              Approve purchase request{' '}
              <span className="font-mono font-medium text-slate-900">
                {requestQuery.data.requestNumber}
              </span>{' '}
              for {formatCurrencyInr(requestQuery.data.estimatedAmount)}?
            </p>
            <div className="mt-4">
              <label htmlFor="approve-remarks" className="block text-xs font-medium text-slate-700">
                Approval Remarks (optional)
              </label>
              <textarea
                id="approve-remarks"
                rows={2}
                maxLength={2000}
                value={approvalRemarks}
                onChange={(e) => setApprovalRemarks(e.target.value)}
                placeholder="Optional note for requester or procurement..."
                className="mt-1 block w-full rounded-lg border border-slate-300 px-3 py-2 text-sm text-slate-900 focus:border-indigo-600 focus:outline-none"
              />
            </div>
            <div className="mt-5 flex justify-end gap-2.5">
              <button
                type="button"
                disabled={isMutating}
                onClick={() => setDialogMode(null)}
                className="rounded-lg border border-slate-300 bg-white px-3.5 py-2 text-xs font-medium text-slate-700 hover:bg-slate-50"
              >
                Cancel
              </button>
              <button
                type="button"
                disabled={isMutating}
                onClick={() => approveMutation.mutate()}
                className="rounded-lg bg-emerald-600 px-3.5 py-2 text-xs font-medium text-white hover:bg-emerald-700 disabled:opacity-60"
              >
                {approveMutation.isPending ? 'Approving...' : 'Confirm Approve'}
              </button>
            </div>
          </div>
        </div>
      )}

      {/* Reject confirmation dialog */}
      {dialogMode === 'reject' && requestQuery.data && (
        <div
          className="fixed inset-0 z-50 flex items-center justify-center bg-slate-900/40 p-4"
          role="dialog"
          aria-modal="true"
          aria-labelledby="reject-dialog-title"
        >
          <form
            onSubmit={handleSubmit((values) => rejectMutation.mutate(values))}
            noValidate
            className="w-full max-w-md rounded-xl border border-slate-200 bg-white p-6 shadow-lg"
          >
            <h2 id="reject-dialog-title" className="text-base font-semibold text-slate-900">
              Reject Purchase Request
            </h2>
            <p className="mt-1 text-sm text-slate-600">
              Provide a clear reason for rejecting{' '}
              <span className="font-mono font-medium text-slate-900">
                {requestQuery.data.requestNumber}
              </span>
              .
            </p>
            <div className="mt-4">
              <label htmlFor="reject-reason" className="block text-xs font-medium text-slate-700">
                Rejection Reason
              </label>
              <textarea
                id="reject-reason"
                rows={3}
                placeholder="Explain why this request is rejected..."
                {...register('reason')}
                className="mt-1.5 block w-full rounded-lg border border-slate-300 px-3 py-2 text-sm text-slate-900 focus:border-red-600 focus:ring-2 focus:ring-red-600/20 focus:outline-none"
              />
              {errors.reason && <p className="mt-1 text-xs text-red-600">{errors.reason.message}</p>}
            </div>
            <div className="mt-5 flex justify-end gap-2.5">
              <button
                type="button"
                disabled={isMutating}
                onClick={() => setDialogMode(null)}
                className="rounded-lg border border-slate-300 bg-white px-3.5 py-2 text-xs font-medium text-slate-700 hover:bg-slate-50"
              >
                Cancel
              </button>
              <button
                type="submit"
                disabled={isMutating}
                className="rounded-lg bg-red-600 px-3.5 py-2 text-xs font-medium text-white hover:bg-red-700 disabled:opacity-60"
              >
                {rejectMutation.isPending ? 'Rejecting...' : 'Confirm Reject'}
              </button>
            </div>
          </form>
        </div>
      )}
    </div>
  );
}
