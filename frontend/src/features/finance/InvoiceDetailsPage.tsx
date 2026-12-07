import { zodResolver } from '@hookform/resolvers/zod';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { AlertCircle, ArrowLeft, CheckCircle2, Cpu, Download } from 'lucide-react';
import { useState } from 'react';
import { useForm } from 'react-hook-form';
import { Link, useParams } from 'react-router-dom';
import { z } from 'zod';
import { DashboardErrorState, DashboardLoadingState, EmptyState } from '../../components/common/StatePanels';
import { StatusBadge } from '../../components/common/StatusBadge';
import { useAuth } from '../../hooks/useAuth';
import { formatCurrencyInr, formatDate, formatDateTime, formatEnumLabel, localTodayIso } from '../../lib/format';
import { ApiError } from '../../services/apiClient';
import { financeService } from '../../services/financeService';
import type { DiscrepancyResponse, PaymentMethod, PaymentResponse } from '../../types/finance';
import type { InvoiceStatus } from '../../types/dashboard';

const NEXT_INVOICE_STATUSES: Record<InvoiceStatus, InvoiceStatus[]> = {
  RECEIVED: ['UNDER_REVIEW', 'REJECTED'],
  UNDER_REVIEW: ['VERIFIED', 'REJECTED'],
  VERIFIED: [],
  REJECTED: [],
};

const resolveSchema = z.object({
  status: z.enum(['RESOLVED', 'DISMISSED']),
  notes: z.string().trim().min(1, 'Resolution justification is required'),
});

const paymentSchema = z.object({
  transactionReference: z.string().trim().min(1, 'Transaction reference is required').max(150),
  paymentDate: z.string().min(1, 'Payment date is required'),
  amount: z.coerce.number().min(0.01, 'Amount must be positive'),
  paymentMethod: z.enum(['BANK_TRANSFER', 'UPI', 'CHEQUE', 'OTHER']),
  notes: z.string().max(4000).optional(),
});

const paymentStatusSchema = z.object({
  status: z.enum(['FAILED', 'REVERSED']),
  reason: z.string().trim().min(1, 'Reason is required').max(4000),
});

export function InvoiceDetailsPage() {
  const { invoiceId } = useParams<{ invoiceId: string }>();
  const queryClient = useQueryClient();
  const { user } = useAuth();
  const isAuditor = user?.role === 'AUDITOR';
  const basePath = isAuditor ? '/auditor' : '/finance';

  const [notice, setNotice] = useState<string | null>(null);
  const [pendingStatus, setPendingStatus] = useState<InvoiceStatus | null>(null);
  const [resolvingDiscrepancy, setResolvingDiscrepancy] = useState<DiscrepancyResponse | null>(null);
  const [updatingPayment, setUpdatingPayment] = useState<PaymentResponse | null>(null);

  const invoiceQuery = useQuery({
    queryKey: ['finance', 'invoices', 'detail', invoiceId],
    queryFn: () => financeService.getInvoice(invoiceId!),
    enabled: Boolean(invoiceId),
  });

  const poQuery = useQuery({
    queryKey: ['finance', 'purchase-orders', 'detail', invoiceQuery.data?.purchaseOrderId],
    queryFn: () => financeService.getPurchaseOrder(invoiceQuery.data!.purchaseOrderId),
    enabled: Boolean(invoiceQuery.data?.purchaseOrderId),
  });

  const extractionQuery = useQuery({
    queryKey: ['finance', 'invoices', 'extraction', invoiceId],
    queryFn: () => financeService.getExtraction(invoiceId!),
    enabled: Boolean(invoiceId),
    retry: false,
  });

  const discrepanciesQuery = useQuery({
    queryKey: ['finance', 'invoices', 'discrepancies', invoiceId],
    queryFn: () => financeService.listDiscrepancies(invoiceId!),
    enabled: Boolean(invoiceId),
  });

  const paymentSummaryQuery = useQuery({
    queryKey: ['finance', 'invoices', 'payment-summary', invoiceId],
    queryFn: () => financeService.getInvoicePaymentSummary(invoiceId!),
    enabled: Boolean(invoiceId),
  });

  const paymentHistoryQuery = useQuery({
    queryKey: ['finance', 'invoices', 'payment-history', invoiceId],
    queryFn: () => financeService.getInvoicePaymentHistory(invoiceId!),
    enabled: Boolean(invoiceId),
  });

  const clearOtherFeedback = (active: 'status' | 'process' | 'resolve' | 'payment' | 'paymentStatus') => {
    setNotice(null);
    setDownloadError(null);
    if (active !== 'status') statusMutation.reset();
    if (active !== 'process') processMutation.reset();
    if (active !== 'resolve') resolveMutation.reset();
    if (active !== 'payment') recordPaymentMutation.reset();
    if (active !== 'paymentStatus') paymentStatusMutation.reset();
  };

  const statusMutation = useMutation({
    mutationFn: (status: InvoiceStatus) => financeService.updateInvoiceStatus(invoiceId!, status),
    onMutate: () => clearOtherFeedback('status'),
    onSuccess: (updated) => {
      setPendingStatus(null);
      setNotice(`Invoice ${updated.invoiceNumber} updated to ${updated.status}.`);
      queryClient.setQueryData(['finance', 'invoices', 'detail', invoiceId], updated);
      queryClient.invalidateQueries({ queryKey: ['finance', 'invoices'] });
      queryClient.invalidateQueries({ queryKey: ['dashboard', 'finance'] });
    },
  });

  const processMutation = useMutation({
    mutationFn: () => financeService.triggerProcessing(invoiceId!),
    onMutate: () => clearOtherFeedback('process'),
    onSuccess: () => {
      setNotice('AI extraction and PO matching completed.');
      queryClient.invalidateQueries({ queryKey: ['finance', 'invoices', 'extraction', invoiceId] });
      queryClient.invalidateQueries({ queryKey: ['finance', 'invoices', 'discrepancies', invoiceId] });
    },
  });

  const resolveForm = useForm<z.infer<typeof resolveSchema>>({
    resolver: zodResolver(resolveSchema),
    defaultValues: { status: 'RESOLVED', notes: '' },
  });

  const resolveMutation = useMutation({
    mutationFn: (values: z.infer<typeof resolveSchema>) =>
      financeService.resolveDiscrepancy(resolvingDiscrepancy!.id, values),
    onMutate: () => clearOtherFeedback('resolve'),
    onSuccess: () => {
      setResolvingDiscrepancy(null);
      resolveForm.reset();
      setNotice('Discrepancy resolution recorded.');
      queryClient.invalidateQueries({ queryKey: ['finance', 'invoices', 'discrepancies', invoiceId] });
    },
  });

  const paymentForm = useForm<z.infer<typeof paymentSchema>>({
    resolver: zodResolver(paymentSchema),
    defaultValues: {
      transactionReference: '',
      paymentDate: localTodayIso(),
      amount: 0,
      paymentMethod: 'BANK_TRANSFER',
      notes: '',
    },
  });

  const recordPaymentMutation = useMutation({
    mutationFn: (values: z.infer<typeof paymentSchema>) =>
      financeService.recordPayment(invoiceId!, {
        transactionReference: values.transactionReference.trim(),
        paymentDate: values.paymentDate,
        amount: values.amount,
        paymentMethod: values.paymentMethod as PaymentMethod,
        notes: values.notes?.trim() || undefined,
      }),
    onMutate: () => clearOtherFeedback('payment'),
    onSuccess: () => {
      paymentForm.reset({
        transactionReference: '',
        paymentDate: localTodayIso(),
        amount: 0,
        paymentMethod: 'BANK_TRANSFER',
        notes: '',
      });
      setNotice('Payment recorded.');
      queryClient.invalidateQueries({ queryKey: ['finance', 'invoices'] });
      queryClient.invalidateQueries({ queryKey: ['finance', 'purchase-orders'] });
      queryClient.invalidateQueries({ queryKey: ['finance', 'payments'] });
      queryClient.invalidateQueries({ queryKey: ['dashboard'] });
    },
  });

  const paymentStatusForm = useForm<z.infer<typeof paymentStatusSchema>>({
    resolver: zodResolver(paymentStatusSchema),
    defaultValues: { status: 'FAILED', reason: '' },
  });

  const paymentStatusMutation = useMutation({
    mutationFn: (values: z.infer<typeof paymentStatusSchema>) =>
      financeService.changePaymentStatus(updatingPayment!.id, values),
    onMutate: () => clearOtherFeedback('paymentStatus'),
    onSuccess: () => {
      setUpdatingPayment(null);
      paymentStatusForm.reset();
      setNotice('Payment status updated.');
      queryClient.invalidateQueries({ queryKey: ['finance', 'invoices'] });
      queryClient.invalidateQueries({ queryKey: ['finance', 'purchase-orders'] });
      queryClient.invalidateQueries({ queryKey: ['finance', 'payments'] });
      queryClient.invalidateQueries({ queryKey: ['dashboard'] });
    },
  });

  const [downloadError, setDownloadError] = useState<string | null>(null);

  const handleDownloadPdf = async () => {
    if (!invoiceQuery.data) return;
    setDownloadError(null);
    try {
      const blob = await financeService.downloadInvoicePdf(invoiceQuery.data.id);
      const url = URL.createObjectURL(blob);
      const link = document.createElement('a');
      link.href = url;
      link.download = invoiceQuery.data.fileName || 'invoice.pdf';
      link.click();
      URL.revokeObjectURL(url);
    } catch (err) {
      setDownloadError(err instanceof ApiError ? err.message : 'Unable to download invoice PDF.');
    }
  };

  const actionError =
    statusMutation.error ??
    processMutation.error ??
    resolveMutation.error ??
    recordPaymentMutation.error ??
    paymentStatusMutation.error;
  const errorMessage =
    downloadError ??
    (actionError ? (actionError instanceof ApiError ? actionError.message : 'Action failed.') : null);

  return (
    <div className="space-y-6">
      <Link
        to={`${basePath}/invoices`}
        className="inline-flex items-center gap-1 text-xs font-medium text-slate-600 hover:text-slate-900"
      >
        <ArrowLeft className="h-3.5 w-3.5" aria-hidden="true" />
        Back to invoices
      </Link>

      {notice && (
        <div
          role="status"
          className="flex items-center gap-2 rounded-xl border border-emerald-200 bg-emerald-50 p-4 text-sm text-emerald-800"
        >
          <CheckCircle2 className="h-4 w-4 shrink-0 text-emerald-600" aria-hidden="true" />
          <span>{notice}</span>
        </div>
      )}

      {errorMessage && (
        <div
          role="alert"
          className="flex items-center gap-2 rounded-xl border border-red-200 bg-red-50 p-4 text-sm text-red-700"
        >
          <AlertCircle className="h-4 w-4 shrink-0" aria-hidden="true" />
          <span>{errorMessage}</span>
        </div>
      )}

      {invoiceQuery.isLoading && <DashboardLoadingState label="Loading invoice..." />}

      {invoiceQuery.isError && (
        <DashboardErrorState
          title="Unable to load invoice"
          message={invoiceQuery.error instanceof ApiError ? invoiceQuery.error.message : 'Failed to load invoice.'}
          onRetry={() => invoiceQuery.refetch()}
        />
      )}

      {invoiceQuery.data && (
        <>
          <section className="rounded-xl border border-slate-200 bg-white p-6 shadow-xs">
            <div className="flex flex-col gap-4 sm:flex-row sm:items-start sm:justify-between">
              <div>
                <div className="flex flex-wrap items-center gap-3">
                  <h1 className="text-xl font-semibold text-slate-900">{invoiceQuery.data.invoiceNumber}</h1>
                  <StatusBadge status={invoiceQuery.data.status} />
                  {paymentSummaryQuery.data && (
                    <StatusBadge status={paymentSummaryQuery.data.paymentStatus} />
                  )}
                </div>
                <p className="mt-1 text-sm text-slate-600">
                  Vendor: <span className="font-medium text-slate-900">{invoiceQuery.data.vendorName}</span> ·
                  File: {invoiceQuery.data.fileName}
                </p>
              </div>

              <div className="flex flex-wrap items-center gap-2">
                <button
                  type="button"
                  onClick={handleDownloadPdf}
                  className="inline-flex items-center gap-1.5 rounded-lg border border-slate-300 bg-white px-3 py-1.5 text-xs font-medium text-slate-700 hover:bg-slate-50"
                >
                  <Download className="h-3.5 w-3.5" aria-hidden="true" />
                  Download PDF
                </button>
                {!isAuditor &&
                  NEXT_INVOICE_STATUSES[invoiceQuery.data.status].map((next) => (
                    <button
                      key={next}
                      type="button"
                      disabled={statusMutation.isPending}
                      onClick={() => setPendingStatus(next)}
                      className={`rounded-lg px-3 py-1.5 text-xs font-medium ${
                        next === 'REJECTED'
                          ? 'border border-red-300 bg-white text-red-700 hover:bg-red-50'
                          : 'bg-indigo-600 text-white hover:bg-indigo-700'
                      }`}
                    >
                      Mark {formatEnumLabel(next)}
                    </button>
                  ))}
              </div>
            </div>

            <dl className="mt-6 grid grid-cols-1 gap-4 border-t border-slate-100 pt-5 text-sm sm:grid-cols-2 lg:grid-cols-4">
              <div>
                <dt className="text-xs font-medium text-slate-500">Invoice Amount</dt>
                <dd className="mt-1 font-semibold text-slate-900">
                  {formatCurrencyInr(invoiceQuery.data.invoiceAmount)}
                </dd>
              </div>
              <div>
                <dt className="text-xs font-medium text-slate-500">Invoice Date</dt>
                <dd className="mt-1 text-slate-800">{formatDate(invoiceQuery.data.invoiceDate)}</dd>
              </div>
              <div>
                <dt className="text-xs font-medium text-slate-500">Due Date</dt>
                <dd className="mt-1 text-slate-800">{formatDate(invoiceQuery.data.dueDate)}</dd>
              </div>
              <div>
                <dt className="text-xs font-medium text-slate-500">Purchase Order</dt>
                <dd className="mt-1 font-mono text-xs text-indigo-700">
                  <Link to={`${basePath}/purchase-orders/${invoiceQuery.data.purchaseOrderId}`} className="hover:underline">
                    {poQuery.data?.poNumber ?? invoiceQuery.data.purchaseOrderId}
                  </Link>
                </dd>
              </div>
            </dl>
          </section>

          {/* AI Extraction & PO Matching */}
          <section className="rounded-xl border border-slate-200 bg-white p-6 shadow-xs">
            <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
              <div>
                <h2 className="text-sm font-semibold text-slate-900">AI Extraction & PO Matching</h2>
                <p className="mt-0.5 text-xs text-slate-500">
                  Extract PDF fields with Gemini and run deterministic 2-way PO comparison.
                </p>
              </div>
              {!isAuditor && (
                <button
                  type="button"
                  disabled={processMutation.isPending}
                  onClick={() => processMutation.mutate()}
                  className="inline-flex items-center gap-1.5 rounded-lg bg-indigo-600 px-3 py-1.5 text-xs font-medium text-white hover:bg-indigo-700 disabled:opacity-60"
                >
                  <Cpu className="h-3.5 w-3.5" aria-hidden="true" />
                  {processMutation.isPending
                    ? 'Processing...'
                    : extractionQuery.data?.status === 'EXTRACTION_FAILED'
                      ? 'Retry Gemini Extraction'
                      : 'Run Extraction & Matching'}
                </button>
              )}
            </div>

            {invoiceQuery.data.status !== 'VERIFIED' && invoiceQuery.data.status !== 'REJECTED' && (
              <p className="mt-3 text-xs text-slate-600">
                Verification eligibility:{' '}
                {!extractionQuery.data ||
                extractionQuery.data.status === 'PENDING_EXTRACTION' ||
                extractionQuery.data.status === 'PROCESSING' ||
                extractionQuery.data.status === 'EXTRACTION_FAILED' ? (
                  <span className="font-medium text-amber-700">
                    Requires completed AI extraction before verification.
                  </span>
                ) : (discrepanciesQuery.data ?? []).some((d) => d.resolutionStatus === 'OPEN') ? (
                  <span className="font-medium text-amber-700">
                    Resolve or dismiss all open discrepancies before verification.
                  </span>
                ) : (
                  <span className="font-medium text-emerald-700">
                    Eligible for verification (extraction completed and no open discrepancies).
                  </span>
                )}
              </p>
            )}

            {extractionQuery.isLoading ? (
              <p role="status" className="mt-4 text-xs text-slate-500">
                Loading extraction status...
              </p>
            ) : extractionQuery.isError &&
              !(extractionQuery.error instanceof ApiError && extractionQuery.error.status === 404) ? (
              <div
                role="alert"
                className="mt-4 flex flex-wrap items-center justify-between gap-2 rounded-lg border border-red-200 bg-red-50 p-3 text-xs text-red-700"
              >
                <span>
                  {extractionQuery.error instanceof ApiError
                    ? extractionQuery.error.message
                    : 'Unable to load extraction status.'}
                </span>
                <button
                  type="button"
                  onClick={() => extractionQuery.refetch()}
                  className="rounded border border-red-300 bg-white px-2.5 py-1 font-medium text-red-700 hover:bg-red-50"
                >
                  Retry
                </button>
              </div>
            ) : extractionQuery.data ? (
              <div className="mt-4 space-y-4">
                <div className="flex flex-wrap items-center gap-3 text-xs text-slate-600">
                  <StatusBadge status={extractionQuery.data.status} />
                  <span>Attempts: {extractionQuery.data.attempts}</span>
                  {extractionQuery.data.completedAt && (
                    <span>Completed: {formatDateTime(extractionQuery.data.completedAt)}</span>
                  )}
                </div>
                {extractionQuery.data.errorMessage && (
                  <p className="text-xs text-red-600">{extractionQuery.data.errorMessage}</p>
                )}
                {extractionQuery.data.data && (
                  <div className="space-y-4">
                    <div className="rounded-lg bg-slate-50 p-4">
                      <h3 className="text-xs font-semibold tracking-wide text-slate-700 uppercase">
                        AI-Extracted Header Fields
                      </h3>
                      <dl className="mt-3 grid grid-cols-1 gap-3 text-xs sm:grid-cols-2 lg:grid-cols-5">
                        <div>
                          <dt className="text-slate-500">Extracted Invoice #</dt>
                          <dd className="mt-0.5 font-mono font-medium text-slate-900">
                            {extractionQuery.data.data.invoiceNumber || '—'}
                          </dd>
                        </div>
                        <div>
                          <dt className="text-slate-500">Extracted Invoice Date</dt>
                          <dd className="mt-0.5 text-slate-900">
                            {extractionQuery.data.data.invoiceDate
                              ? formatDate(extractionQuery.data.data.invoiceDate)
                              : '—'}
                          </dd>
                        </div>
                        <div>
                          <dt className="text-slate-500">Extracted Due Date</dt>
                          <dd className="mt-0.5 text-slate-900">
                            {extractionQuery.data.data.dueDate
                              ? formatDate(extractionQuery.data.data.dueDate)
                              : '—'}
                          </dd>
                        </div>
                        <div>
                          <dt className="text-slate-500">Extracted Vendor</dt>
                          <dd className="mt-0.5 font-medium text-slate-900">
                            {extractionQuery.data.data.vendorName || '—'}
                          </dd>
                        </div>
                        <div>
                          <dt className="text-slate-500">Extracted Vendor GSTIN</dt>
                          <dd className="mt-0.5 font-mono text-slate-900">
                            {extractionQuery.data.data.vendorGstin || '—'}
                          </dd>
                        </div>
                        <div>
                          <dt className="text-slate-500">Extracted PO #</dt>
                          <dd className="mt-0.5 font-mono text-slate-900">
                            {extractionQuery.data.data.poNumber || '—'}
                          </dd>
                        </div>
                        <div>
                          <dt className="text-slate-500">Currency</dt>
                          <dd className="mt-0.5 text-slate-900">{extractionQuery.data.data.currency || '—'}</dd>
                        </div>
                        <div>
                          <dt className="text-slate-500">Extracted Subtotal</dt>
                          <dd className="mt-0.5 text-slate-900">
                            {extractionQuery.data.data.subtotal !== null
                              ? formatCurrencyInr(extractionQuery.data.data.subtotal)
                              : '—'}
                          </dd>
                        </div>
                        <div>
                          <dt className="text-slate-500">Extracted Tax</dt>
                          <dd className="mt-0.5 text-slate-900">
                            {extractionQuery.data.data.taxAmount !== null
                              ? formatCurrencyInr(extractionQuery.data.data.taxAmount)
                              : '—'}
                          </dd>
                        </div>
                        <div>
                          <dt className="text-slate-500">Extracted Total</dt>
                          <dd className="mt-0.5 font-semibold text-slate-900">
                            {extractionQuery.data.data.totalAmount !== null
                              ? formatCurrencyInr(extractionQuery.data.data.totalAmount)
                              : '—'}
                          </dd>
                        </div>
                      </dl>
                    </div>

                    {extractionQuery.data.data.lineItems.length > 0 && (
                      <div className="overflow-x-auto rounded-lg border border-slate-200">
                        <table className="min-w-full divide-y divide-slate-200 text-left text-xs">
                          <thead className="bg-slate-50">
                            <tr className="font-medium tracking-wide text-slate-500 uppercase">
                              <th className="px-3 py-2">Extracted Description</th>
                              <th className="px-3 py-2 text-right">Qty</th>
                              <th className="px-3 py-2 text-right">Unit Price</th>
                              <th className="px-3 py-2 text-right">Tax Rate</th>
                              <th className="px-3 py-2 text-right">Line Total</th>
                            </tr>
                          </thead>
                          <tbody className="divide-y divide-slate-100 bg-white">
                            {extractionQuery.data.data.lineItems.map((item, idx) => (
                              <tr key={`${item.description ?? 'item'}-${idx}`}>
                                <td className="px-3 py-2 text-slate-900">{item.description || '—'}</td>
                                <td className="px-3 py-2 text-right text-slate-700">{item.quantity ?? '—'}</td>
                                <td className="px-3 py-2 text-right text-slate-700">
                                  {item.unitPrice !== null ? formatCurrencyInr(item.unitPrice) : '—'}
                                </td>
                                <td className="px-3 py-2 text-right text-slate-700">
                                  {item.taxRate !== null ? `${item.taxRate}%` : '—'}
                                </td>
                                <td className="px-3 py-2 text-right font-medium text-slate-900">
                                  {item.lineTotal !== null ? formatCurrencyInr(item.lineTotal) : '—'}
                                </td>
                              </tr>
                            ))}
                          </tbody>
                        </table>
                      </div>
                    )}
                  </div>
                )}
              </div>
            ) : (
              <p className="mt-4 text-xs text-slate-500">
                Pending extraction: no AI extraction run has been recorded for this invoice yet.
              </p>
            )}
          </section>

          {/* Discrepancies */}
          <section className="rounded-xl border border-slate-200 bg-white p-6 shadow-xs">
            <h2 className="text-sm font-semibold text-slate-900">PO Matching Discrepancies</h2>
            <div className="mt-4">
              {discrepanciesQuery.isLoading ? (
                <p role="status" className="text-xs text-slate-500">
                  Loading discrepancies...
                </p>
              ) : discrepanciesQuery.isError ? (
                <div
                  role="alert"
                  className="flex flex-wrap items-center justify-between gap-2 rounded-lg border border-red-200 bg-red-50 p-3 text-xs text-red-700"
                >
                  <span>
                    {discrepanciesQuery.error instanceof ApiError
                      ? discrepanciesQuery.error.message
                      : 'Unable to load discrepancies.'}
                  </span>
                  <button
                    type="button"
                    onClick={() => discrepanciesQuery.refetch()}
                    className="rounded border border-red-300 bg-white px-2.5 py-1 font-medium text-red-700 hover:bg-red-50"
                  >
                    Retry
                  </button>
                </div>
              ) : !discrepanciesQuery.data || discrepanciesQuery.data.length === 0 ? (
                <EmptyState
                  title="No discrepancies flagged"
                  description="Detected mismatches between the extracted invoice and PO will appear here."
                />
              ) : (
                <div className="overflow-x-auto">
                  <table className="min-w-full divide-y divide-slate-200 text-left text-sm">
                    <thead>
                      <tr className="text-xs font-medium tracking-wide text-slate-500 uppercase">
                        <th className="py-2.5 pr-4">Type</th>
                        <th className="py-2.5 pr-4">Expected</th>
                        <th className="py-2.5 pr-4">Actual</th>
                        <th className="py-2.5 pr-4">Status</th>
                        <th className="py-2.5 pr-4">Notes</th>
                        {!isAuditor && <th className="py-2.5 text-right">Action</th>}
                      </tr>
                    </thead>
                    <tbody className="divide-y divide-slate-100">
                      {discrepanciesQuery.data.map((d) => (
                        <tr key={d.id}>
                          <td className="py-3 pr-4 font-medium text-slate-900">{formatEnumLabel(d.type)}</td>
                          <td className="py-3 pr-4 text-xs text-slate-600">{d.expectedValue ?? '—'}</td>
                          <td className="py-3 pr-4 text-xs text-slate-600">{d.actualValue ?? '—'}</td>
                          <td className="py-3 pr-4">
                            <StatusBadge status={d.resolutionStatus} />
                          </td>
                          <td className="py-3 pr-4 text-xs text-slate-600">{d.resolutionNotes ?? d.description}</td>
                          {!isAuditor && (
                            <td className="py-3 text-right">
                              {d.resolutionStatus === 'OPEN' && (
                                <button
                                  type="button"
                                  onClick={() => {
                                    resolveForm.reset({ status: 'RESOLVED', notes: '' });
                                    setResolvingDiscrepancy(d);
                                  }}
                                  className="rounded-lg border border-slate-300 bg-white px-2.5 py-1 text-xs font-medium text-slate-700 hover:bg-slate-50"
                                >
                                  Resolve
                                </button>
                              )}
                            </td>
                          )}
                        </tr>
                      ))}
                    </tbody>
                  </table>
                </div>
              )}
            </div>
          </section>

          {/* Payments */}
          <section className="rounded-xl border border-slate-200 bg-white p-6 shadow-xs">
            <h2 className="text-sm font-semibold text-slate-900">Payments</h2>
            {(paymentSummaryQuery.isLoading || paymentHistoryQuery.isLoading) && (
              <p role="status" className="mt-4 text-xs text-slate-500">
                Loading payment details...
              </p>
            )}
            {(paymentSummaryQuery.isError || paymentHistoryQuery.isError) && (
              <div
                role="alert"
                className="mt-4 flex flex-wrap items-center justify-between gap-2 rounded-lg border border-red-200 bg-red-50 p-3 text-xs text-red-700"
              >
                <span>Unable to load payment details.</span>
                <button
                  type="button"
                  onClick={() => {
                    paymentSummaryQuery.refetch();
                    paymentHistoryQuery.refetch();
                  }}
                  className="rounded border border-red-300 bg-white px-2.5 py-1 font-medium text-red-700 hover:bg-red-50"
                >
                  Retry
                </button>
              </div>
            )}
            {paymentSummaryQuery.data && (
              <div className="mt-4 grid grid-cols-1 gap-4 rounded-lg bg-slate-50 p-4 text-sm sm:grid-cols-4">
                <div>
                  <p className="text-xs text-slate-500">Invoice Total</p>
                  <p className="font-semibold text-slate-900">
                    {formatCurrencyInr(paymentSummaryQuery.data.invoiceAmount)}
                  </p>
                </div>
                <div>
                  <p className="text-xs text-slate-500">Total Paid (Recorded)</p>
                  <p className="font-semibold text-emerald-700">
                    {formatCurrencyInr(paymentSummaryQuery.data.paidAmount)}
                  </p>
                </div>
                <div>
                  <p className="text-xs text-slate-500">Outstanding Balance</p>
                  <p className="font-semibold text-slate-900">
                    {formatCurrencyInr(paymentSummaryQuery.data.outstandingBalance)}
                  </p>
                </div>
                <div>
                  <p className="text-xs text-slate-500">Payment Status</p>
                  <div className="mt-1">
                    <StatusBadge status={paymentSummaryQuery.data.paymentStatus} />
                  </div>
                </div>
              </div>
            )}

            {!isAuditor &&
              invoiceQuery.data.status === 'VERIFIED' &&
              (paymentSummaryQuery.data?.outstandingBalance ?? 0) > 0 && (
                <form
                  onSubmit={paymentForm.handleSubmit((values) => recordPaymentMutation.mutate(values))}
                  noValidate
                  className="mt-5 rounded-lg border border-slate-200 p-4"
                >
                  <h3 className="text-xs font-semibold text-slate-800 uppercase">Record Payment</h3>
                  <div className="mt-3 grid grid-cols-1 gap-3 sm:grid-cols-4">
                    <div>
                      <label htmlFor="pay-ref" className="block text-xs font-medium text-slate-700">
                        Transaction Ref
                      </label>
                      <input
                        id="pay-ref"
                        type="text"
                        {...paymentForm.register('transactionReference')}
                        className="mt-1 block w-full rounded-lg border border-slate-300 px-3 py-1.5 text-sm"
                      />
                      {paymentForm.formState.errors.transactionReference && (
                        <p className="mt-1 text-xs text-red-600">
                          {paymentForm.formState.errors.transactionReference.message}
                        </p>
                      )}
                    </div>
                    <div>
                      <label htmlFor="pay-amt" className="block text-xs font-medium text-slate-700">
                        Amount (INR)
                      </label>
                      <input
                        id="pay-amt"
                        type="number"
                        step="0.01"
                        {...paymentForm.register('amount')}
                        className="mt-1 block w-full rounded-lg border border-slate-300 px-3 py-1.5 text-sm"
                      />
                      {paymentForm.formState.errors.amount && (
                        <p className="mt-1 text-xs text-red-600">
                          {paymentForm.formState.errors.amount.message}
                        </p>
                      )}
                    </div>
                    <div>
                      <label htmlFor="pay-method" className="block text-xs font-medium text-slate-700">
                        Method
                      </label>
                      <select
                        id="pay-method"
                        {...paymentForm.register('paymentMethod')}
                        className="mt-1 block w-full rounded-lg border border-slate-300 bg-white px-3 py-1.5 text-sm"
                      >
                        <option value="BANK_TRANSFER">Bank Transfer</option>
                        <option value="UPI">UPI</option>
                        <option value="CHEQUE">Cheque</option>
                        <option value="OTHER">Other</option>
                      </select>
                    </div>
                    <div>
                      <label htmlFor="pay-date" className="block text-xs font-medium text-slate-700">
                        Payment Date
                      </label>
                      <input
                        id="pay-date"
                        type="date"
                        {...paymentForm.register('paymentDate')}
                        className="mt-1 block w-full rounded-lg border border-slate-300 px-3 py-1.5 text-sm"
                      />
                      {paymentForm.formState.errors.paymentDate && (
                        <p className="mt-1 text-xs text-red-600">
                          {paymentForm.formState.errors.paymentDate.message}
                        </p>
                      )}
                    </div>
                  </div>
                  <div className="mt-3">
                    <label htmlFor="pay-notes" className="block text-xs font-medium text-slate-700">
                      Notes (optional)
                    </label>
                    <input
                      id="pay-notes"
                      type="text"
                      {...paymentForm.register('notes')}
                      placeholder="Optional payment reference or remarks"
                      className="mt-1 block w-full rounded-lg border border-slate-300 px-3 py-1.5 text-sm"
                    />
                    {paymentForm.formState.errors.notes && (
                      <p className="mt-1 text-xs text-red-600">
                        {paymentForm.formState.errors.notes.message}
                      </p>
                    )}
                  </div>
                  <div className="mt-3 flex justify-end">
                    <button
                      type="submit"
                      disabled={recordPaymentMutation.isPending}
                      className="rounded-lg bg-indigo-600 px-3.5 py-1.5 text-xs font-medium text-white hover:bg-indigo-700 disabled:opacity-60"
                    >
                      {recordPaymentMutation.isPending ? 'Recording...' : 'Record Payment'}
                    </button>
                  </div>
                </form>
              )}

            <div className="mt-5">
              {!paymentHistoryQuery.data || paymentHistoryQuery.data.length === 0 ? (
                <EmptyState
                  title="No payments recorded"
                  description="Payments recorded against this verified invoice will appear here."
                />
              ) : (
                <div className="overflow-x-auto">
                  <table className="min-w-full divide-y divide-slate-200 text-left text-sm">
                    <thead>
                      <tr className="text-xs font-medium tracking-wide text-slate-500 uppercase">
                        <th className="py-2.5 pr-4">Reference</th>
                        <th className="py-2.5 pr-4">Method</th>
                        <th className="py-2.5 pr-4">Date</th>
                        <th className="py-2.5 pr-4">Status</th>
                        <th className="py-2.5 pr-4 text-right">Amount</th>
                        {!isAuditor && <th className="py-2.5 text-right">Action</th>}
                      </tr>
                    </thead>
                    <tbody className="divide-y divide-slate-100">
                      {paymentHistoryQuery.data.map((p) => (
                        <tr key={p.id}>
                          <td className="py-3 pr-4 font-mono text-xs text-slate-900">{p.transactionReference}</td>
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
                                    paymentStatusForm.reset({ status: 'FAILED', reason: '' });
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
              )}
            </div>
          </section>
        </>
      )}

      {/* Invoice status confirmation dialog */}
      {pendingStatus && invoiceQuery.data && (
        <div
          className="fixed inset-0 z-50 flex items-center justify-center bg-slate-900/40 p-4"
          role="dialog"
          aria-modal="true"
          aria-labelledby="inv-status-modal-title"
          onKeyDown={(e) => {
            if (e.key === 'Escape' && !statusMutation.isPending) setPendingStatus(null);
          }}
        >
          <div className="w-full max-w-md rounded-xl border border-slate-200 bg-white p-6 shadow-lg">
            <h2 id="inv-status-modal-title" className="text-base font-semibold text-slate-900">
              Confirm Invoice Status
            </h2>
            <p className="mt-2 text-sm text-slate-600">
              Update invoice <span className="font-mono font-medium">{invoiceQuery.data.invoiceNumber}</span> to{' '}
              <span className="font-medium text-slate-900">{pendingStatus}</span>?
            </p>
            {statusMutation.error && (
              <div role="alert" className="mt-3 rounded-lg border border-red-200 bg-red-50 p-3 text-xs text-red-700">
                {statusMutation.error instanceof ApiError ? statusMutation.error.message : 'Unable to update invoice status.'}
              </div>
            )}
            <div className="mt-5 flex justify-end gap-2.5">
              <button
                type="button"
                disabled={statusMutation.isPending}
                onClick={() => setPendingStatus(null)}
                className="rounded-lg border border-slate-300 bg-white px-3.5 py-2 text-xs font-medium text-slate-700 disabled:opacity-60"
              >
                Cancel
              </button>
              <button
                type="button"
                disabled={statusMutation.isPending}
                onClick={() => statusMutation.mutate(pendingStatus)}
                className="rounded-lg bg-indigo-600 px-3.5 py-2 text-xs font-medium text-white hover:bg-indigo-700 disabled:opacity-60"
              >
                Confirm
              </button>
            </div>
          </div>
        </div>
      )}

      {/* Discrepancy resolution dialog */}
      {resolvingDiscrepancy && (
        <div
          className="fixed inset-0 z-50 flex items-center justify-center bg-slate-900/40 p-4"
          role="dialog"
          aria-modal="true"
          aria-labelledby="resolve-discrepancy-modal-title"
          onKeyDown={(e) => {
            if (e.key === 'Escape' && !resolveMutation.isPending) setResolvingDiscrepancy(null);
          }}
        >
          <form
            onSubmit={resolveForm.handleSubmit((values) => resolveMutation.mutate(values))}
            noValidate
            className="w-full max-w-md rounded-xl border border-slate-200 bg-white p-6 shadow-lg"
          >
            <h2 id="resolve-discrepancy-modal-title" className="text-base font-semibold text-slate-900">
              Resolve Discrepancy
            </h2>
            <p className="mt-1 text-xs text-slate-600">{resolvingDiscrepancy.description}</p>
            {resolveMutation.error && (
              <div role="alert" className="mt-3 rounded-lg border border-red-200 bg-red-50 p-3 text-xs text-red-700">
                {resolveMutation.error instanceof ApiError ? resolveMutation.error.message : 'Unable to resolve discrepancy.'}
              </div>
            )}
            <div className="mt-4 space-y-3">
              <div>
                <label htmlFor="res-status" className="block text-xs font-medium text-slate-700">
                  Resolution
                </label>
                <select
                  id="res-status"
                  {...resolveForm.register('status')}
                  className="mt-1 block w-full rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm"
                >
                  <option value="RESOLVED">Resolved</option>
                  <option value="DISMISSED">Dismissed</option>
                </select>
              </div>
              <div>
                <label htmlFor="res-notes" className="block text-xs font-medium text-slate-700">
                  Justification Notes
                </label>
                <textarea
                  id="res-notes"
                  rows={3}
                  {...resolveForm.register('notes')}
                  className="mt-1 block w-full rounded-lg border border-slate-300 px-3 py-2 text-sm"
                />
                {resolveForm.formState.errors.notes && (
                  <p className="mt-1 text-xs text-red-600">{resolveForm.formState.errors.notes.message}</p>
                )}
              </div>
            </div>
            <div className="mt-5 flex justify-end gap-2.5">
              <button
                type="button"
                onClick={() => setResolvingDiscrepancy(null)}
                className="rounded-lg border border-slate-300 bg-white px-3.5 py-2 text-xs font-medium text-slate-700"
              >
                Cancel
              </button>
              <button
                type="submit"
                disabled={resolveMutation.isPending}
                className="rounded-lg bg-indigo-600 px-3.5 py-2 text-xs font-medium text-white hover:bg-indigo-700 disabled:opacity-60"
              >
                Save Resolution
              </button>
            </div>
          </form>
        </div>
      )}

      {/* Payment status update dialog */}
      {updatingPayment && (
        <div
          className="fixed inset-0 z-50 flex items-center justify-center bg-slate-900/40 p-4"
          role="dialog"
          aria-modal="true"
          aria-labelledby="payment-status-modal-title"
          onKeyDown={(e) => {
            if (e.key === 'Escape' && !paymentStatusMutation.isPending) setUpdatingPayment(null);
          }}
        >
          <form
            onSubmit={paymentStatusForm.handleSubmit((values) => paymentStatusMutation.mutate(values))}
            noValidate
            className="w-full max-w-md rounded-xl border border-slate-200 bg-white p-6 shadow-lg"
          >
            <h2 id="payment-status-modal-title" className="text-base font-semibold text-slate-900">
              Update Payment Status
            </h2>
            <p className="mt-1 font-mono text-xs text-slate-600">{updatingPayment.transactionReference}</p>
            {paymentStatusMutation.error && (
              <div role="alert" className="mt-3 rounded-lg border border-red-200 bg-red-50 p-3 text-xs text-red-700">
                {paymentStatusMutation.error instanceof ApiError ? paymentStatusMutation.error.message : 'Unable to update payment status.'}
              </div>
            )}
            <div className="mt-4 space-y-3">
              <div>
                <label htmlFor="ps-status" className="block text-xs font-medium text-slate-700">
                  New Status
                </label>
                <select
                  id="ps-status"
                  {...paymentStatusForm.register('status')}
                  className="mt-1 block w-full rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm"
                >
                  <option value="FAILED">Failed</option>
                  <option value="REVERSED">Reversed</option>
                </select>
              </div>
              <div>
                <label htmlFor="ps-reason" className="block text-xs font-medium text-slate-700">
                  Reason
                </label>
                <textarea
                  id="ps-reason"
                  rows={3}
                  {...paymentStatusForm.register('reason')}
                  className="mt-1 block w-full rounded-lg border border-slate-300 px-3 py-2 text-sm"
                />
                {paymentStatusForm.formState.errors.reason && (
                  <p className="mt-1 text-xs text-red-600">{paymentStatusForm.formState.errors.reason.message}</p>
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
                disabled={paymentStatusMutation.isPending}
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
