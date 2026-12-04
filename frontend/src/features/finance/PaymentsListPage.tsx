import { zodResolver } from '@hookform/resolvers/zod';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { CheckCircle2, ChevronLeft, ChevronRight } from 'lucide-react';
import { useState } from 'react';
import { useForm } from 'react-hook-form';
import { Link } from 'react-router-dom';
import { z } from 'zod';
import { DashboardErrorState, DashboardLoadingState, EmptyState } from '../../components/common/StatePanels';
import { StatusBadge } from '../../components/common/StatusBadge';
import { useAuth } from '../../hooks/useAuth';
import { formatCurrencyInr, formatDate, formatEnumLabel } from '../../lib/format';
import { ApiError } from '../../services/apiClient';
import { financeService } from '../../services/financeService';
import type { PaymentResponse, PaymentStatus } from '../../types/finance';

const statusSchema = z.object({
  status: z.enum(['FAILED', 'REVERSED']),
  reason: z.string().trim().min(1, 'Reason is required').max(4000),
});

export function PaymentsListPage() {
  const queryClient = useQueryClient();
  const { user } = useAuth();
  const isAuditor = user?.role === 'AUDITOR';
  const basePath = isAuditor ? '/auditor' : '/finance';
  const [status, setStatus] = useState<PaymentStatus | ''>('');
  const [page, setPage] = useState(0);
  const [notice, setNotice] = useState<string | null>(null);
  const [updatingPayment, setUpdatingPayment] = useState<PaymentResponse | null>(null);

  const paymentsQuery = useQuery({
    queryKey: ['finance', 'payments', status, page],
    queryFn: () =>
      financeService.listPayments({
        status: status || undefined,
        page,
        size: 10,
      }),
  });

  const form = useForm<z.infer<typeof statusSchema>>({
    resolver: zodResolver(statusSchema),
    defaultValues: { status: 'FAILED', reason: '' },
  });

  const statusMutation = useMutation({
    mutationFn: (values: z.infer<typeof statusSchema>) =>
      financeService.changePaymentStatus(updatingPayment!.id, values),
    onSuccess: (updated) => {
      setUpdatingPayment(null);
      form.reset();
      setNotice(`Payment ${updated.transactionReference} updated to ${updated.status}.`);
      queryClient.invalidateQueries({ queryKey: ['finance', 'payments'] });
      queryClient.invalidateQueries({ queryKey: ['finance', 'invoices'] });
      queryClient.invalidateQueries({ queryKey: ['finance', 'purchase-orders'] });
      queryClient.invalidateQueries({ queryKey: ['dashboard'] });
    },
  });

  return (
    <div className="space-y-6">
      <div>
        <h1 className="text-xl font-semibold text-slate-900">Payments</h1>
        <p className="mt-1 text-sm text-slate-600">
          {isAuditor
            ? 'Read-only view of recorded, failed, and reversed vendor invoice payments in INR.'
            : 'Track recorded, failed, and reversed vendor invoice payments in INR.'}
        </p>
      </div>

      {notice && (
        <div
          role="status"
          className="flex items-center gap-2 rounded-xl border border-emerald-200 bg-emerald-50 p-4 text-sm text-emerald-800"
        >
          <CheckCircle2 className="h-4 w-4 shrink-0 text-emerald-600" aria-hidden="true" />
          <span>{notice}</span>
        </div>
      )}

      <div className="flex flex-wrap items-end gap-3 rounded-xl border border-slate-200 bg-white p-4 shadow-xs">
        <div>
          <label htmlFor="pay-status-filter" className="block text-xs font-medium text-slate-600">
            Status
          </label>
          <select
            id="pay-status-filter"
            value={status}
            onChange={(e) => {
              setStatus(e.target.value as PaymentStatus | '');
              setPage(0);
            }}
            className="mt-1 rounded-lg border border-slate-300 bg-white px-3 py-1.5 text-xs text-slate-800"
          >
            <option value="">All Statuses</option>
            <option value="RECORDED">Recorded</option>
            <option value="FAILED">Failed</option>
            <option value="REVERSED">Reversed</option>
          </select>
        </div>
      </div>

      {paymentsQuery.isLoading && <DashboardLoadingState label="Loading payments..." />}

      {paymentsQuery.isError && (
        <DashboardErrorState
          title="Unable to load payments"
          message={paymentsQuery.error instanceof ApiError ? paymentsQuery.error.message : 'Failed to load payments.'}
          onRetry={() => paymentsQuery.refetch()}
        />
      )}

      {paymentsQuery.data && (
        <section className="rounded-xl border border-slate-200 bg-white p-5 shadow-xs">
          {paymentsQuery.data.payments.length === 0 ? (
            <EmptyState
              title="No payments found"
              description="Payments recorded against verified invoices will appear here."
            />
          ) : (
            <>
              <div className="overflow-x-auto">
                <table className="min-w-full divide-y divide-slate-200 text-left text-sm">
                  <thead>
                    <tr className="text-xs font-medium tracking-wide text-slate-500 uppercase">
                      <th className="py-2.5 pr-4">Reference</th>
                      <th className="py-2.5 pr-4">Invoice</th>
                      <th className="py-2.5 pr-4">Method</th>
                      <th className="py-2.5 pr-4">Date</th>
                      <th className="py-2.5 pr-4">Status</th>
                      <th className="py-2.5 pr-4 text-right">Amount</th>
                      {!isAuditor && <th className="py-2.5 text-right">Action</th>}
                    </tr>
                  </thead>
                  <tbody className="divide-y divide-slate-100">
                    {paymentsQuery.data.payments.map((p) => (
                      <tr key={p.id}>
                        <td className="py-3 pr-4 font-mono text-xs font-medium text-slate-900">
                          {p.transactionReference}
                        </td>
                        <td className="py-3 pr-4 font-mono text-xs text-indigo-700">
                          <Link to={`${basePath}/invoices/${p.invoiceId}`} className="hover:underline">
                            {p.invoiceId}
                          </Link>
                        </td>
                        <td className="py-3 pr-4 text-slate-600">{formatEnumLabel(p.paymentMethod)}</td>
                        <td className="py-3 pr-4 text-slate-600">{formatDate(p.paymentDate)}</td>
                        <td className="py-3 pr-4">
                          <StatusBadge status={p.status} />
                        </td>
                        <td className="py-3 pr-4 text-right font-medium text-slate-900">
                          {formatCurrencyInr(p.amount)}
                        </td>
                        {!isAuditor && (
                          <td className="py-3 text-right">
                            {p.status === 'RECORDED' && (
                              <button
                                type="button"
                                onClick={() => {
                                  form.reset({ status: 'FAILED', reason: '' });
                                  setUpdatingPayment(p);
                                }}
                                className="rounded-lg border border-slate-300 bg-white px-2.5 py-1 text-xs font-medium text-slate-700 hover:bg-slate-50"
                              >
                                Update Status
                              </button>
                            )}
                          </td>
                        )}
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>

              <div className="mt-4 flex flex-col items-center justify-between gap-3 border-t border-slate-100 pt-4 text-xs text-slate-600 sm:flex-row">
                <span>
                  Page {paymentsQuery.data.page + 1} of {Math.max(1, paymentsQuery.data.totalPages)} (
                  {paymentsQuery.data.totalElements} total)
                </span>
                <div className="flex items-center gap-2">
                  <button
                    type="button"
                    disabled={page === 0}
                    onClick={() => setPage((p) => Math.max(0, p - 1))}
                    className="inline-flex items-center gap-1 rounded-lg border border-slate-300 bg-white px-3 py-1.5 font-medium text-slate-700 hover:bg-slate-50 disabled:opacity-50"
                  >
                    <ChevronLeft className="h-3.5 w-3.5" aria-hidden="true" />
                    Previous
                  </button>
                  <button
                    type="button"
                    disabled={paymentsQuery.data.last}
                    onClick={() => setPage((p) => p + 1)}
                    className="inline-flex items-center gap-1 rounded-lg border border-slate-300 bg-white px-3 py-1.5 font-medium text-slate-700 hover:bg-slate-50 disabled:opacity-50"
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

      {updatingPayment && (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-slate-900/40 p-4" role="dialog" aria-modal="true">
          <form
            onSubmit={form.handleSubmit((values) => statusMutation.mutate(values))}
            noValidate
            className="w-full max-w-md rounded-xl border border-slate-200 bg-white p-6 shadow-lg"
          >
            <h2 className="text-base font-semibold text-slate-900">Update Payment Status</h2>
            <p className="mt-1 font-mono text-xs text-slate-600">{updatingPayment.transactionReference}</p>
            {statusMutation.isError && (
              <div
                role="alert"
                className="mt-3 rounded-lg border border-red-200 bg-red-50 p-2.5 text-xs text-red-700"
              >
                {statusMutation.error instanceof ApiError
                  ? statusMutation.error.message
                  : 'Unable to update payment status.'}
              </div>
            )}
            <div className="mt-4 space-y-3">
              <div>
                <label htmlFor="plist-status" className="block text-xs font-medium text-slate-700">
                  New Status
                </label>
                <select
                  id="plist-status"
                  {...form.register('status')}
                  className="mt-1 block w-full rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm"
                >
                  <option value="FAILED">Failed</option>
                  <option value="REVERSED">Reversed</option>
                </select>
              </div>
              <div>
                <label htmlFor="plist-reason" className="block text-xs font-medium text-slate-700">
                  Reason
                </label>
                <textarea
                  id="plist-reason"
                  rows={3}
                  {...form.register('reason')}
                  className="mt-1 block w-full rounded-lg border border-slate-300 px-3 py-2 text-sm"
                />
                {form.formState.errors.reason && (
                  <p className="mt-1 text-xs text-red-600">{form.formState.errors.reason.message}</p>
                )}
              </div>
            </div>
            <div className="mt-5 flex justify-end gap-2.5">
              <button
                type="button"
                onClick={() => setUpdatingPayment(null)}
                className="rounded-lg border border-slate-300 bg-white px-3.5 py-2 text-xs font-medium text-slate-700"
              >
                Cancel
              </button>
              <button
                type="submit"
                disabled={statusMutation.isPending}
                className="rounded-lg bg-red-600 px-3.5 py-2 text-xs font-medium text-white hover:bg-red-700 disabled:opacity-60"
              >
                Update Status
              </button>
            </div>
          </form>
        </div>
      )}
    </div>
  );
}
