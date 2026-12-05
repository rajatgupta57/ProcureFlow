import { zodResolver } from '@hookform/resolvers/zod';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { AlertCircle, ChevronLeft, ChevronRight, Upload, X } from 'lucide-react';
import { useState } from 'react';
import { useForm } from 'react-hook-form';
import { Link } from 'react-router-dom';
import { z } from 'zod';
import { DashboardErrorState, DashboardLoadingState, EmptyState } from '../../components/common/StatePanels';
import { StatusBadge } from '../../components/common/StatusBadge';
import { useAuth } from '../../hooks/useAuth';
import { formatCurrencyInr, formatDate, localTodayIso } from '../../lib/format';
import { ApiError } from '../../services/apiClient';
import { financeService } from '../../services/financeService';
import type { InvoiceStatus } from '../../types/dashboard';

const INVOICE_STATUSES: Array<InvoiceStatus | ''> = ['', 'RECEIVED', 'UNDER_REVIEW', 'VERIFIED', 'REJECTED'];
const MAX_PDF_BYTES = 10 * 1024 * 1024;

const uploadInvoiceSchema = z
  .object({
    invoiceNumber: z.string().trim().min(1, 'Invoice number is required').max(100, 'Max 100 characters'),
    purchaseOrderId: z.string().trim().uuid('Select a valid Purchase Order'),
    invoiceDate: z.string().min(1, 'Invoice date is required'),
    dueDate: z.string().optional(),
    invoiceAmount: z.coerce.number().min(0.01, 'Amount must be at least 0.01'),
    taxAmount: z.coerce.number().min(0, 'Tax cannot be negative').optional(),
  })
  .refine((data) => !data.dueDate || data.dueDate >= data.invoiceDate, {
    message: 'Due date cannot be before invoice date',
    path: ['dueDate'],
  });

type UploadInvoiceValues = z.infer<typeof uploadInvoiceSchema>;

export function InvoicesListPage() {
  const queryClient = useQueryClient();
  const { user } = useAuth();
  const isAuditor = user?.role === 'AUDITOR';
  const basePath = isAuditor ? '/auditor' : '/finance';
  const [status, setStatus] = useState<InvoiceStatus | ''>('');
  const [vendorId, setVendorId] = useState('');
  const [purchaseOrderId, setPurchaseOrderId] = useState('');
  const [page, setPage] = useState(0);
  const [showUpload, setShowUpload] = useState(false);
  const [pdfFile, setPdfFile] = useState<File | null>(null);
  const [fileError, setFileError] = useState<string | null>(null);

  const vendorsQuery = useQuery({
    queryKey: ['finance', 'vendors'],
    queryFn: () => financeService.listVendors(),
  });

  const posQuery = useQuery({
    queryKey: ['finance', 'purchase-orders', 'lookup'],
    queryFn: () => financeService.listPurchaseOrders({ size: 100 }),
  });

  const allPos = posQuery.data?.content ?? [];
  const uploadablePos = allPos.filter((po) => po.status === 'SENT' || po.status === 'PARTIALLY_BILLED');
  const poNumberById = new Map(allPos.map((po) => [po.id, po.poNumber]));

  const invoicesQuery = useQuery({
    queryKey: ['finance', 'invoices', status, vendorId, purchaseOrderId, page],
    queryFn: () =>
      financeService.listInvoices({
        status: status || undefined,
        vendorId: vendorId || undefined,
        purchaseOrderId: purchaseOrderId || undefined,
        page,
        size: 10,
      }),
  });

  const {
    register,
    handleSubmit,
    reset,
    formState: { errors },
  } = useForm<UploadInvoiceValues>({
    resolver: zodResolver(uploadInvoiceSchema),
    defaultValues: {
      invoiceNumber: '',
      purchaseOrderId: '',
      invoiceDate: localTodayIso(),
      dueDate: '',
      invoiceAmount: 0,
      taxAmount: undefined,
    },
  });

  const uploadMutation = useMutation({
    mutationFn: (values: UploadInvoiceValues) => {
      if (!pdfFile) throw new Error('Please select a PDF file.');
      return financeService.registerInvoice(
        {
          invoiceNumber: values.invoiceNumber.trim(),
          purchaseOrderId: values.purchaseOrderId.trim(),
          invoiceDate: values.invoiceDate,
          dueDate: values.dueDate || undefined,
          invoiceAmount: values.invoiceAmount,
          taxAmount: values.taxAmount,
        },
        pdfFile,
      );
    },
    onSuccess: () => {
      setShowUpload(false);
      setPdfFile(null);
      reset();
      queryClient.invalidateQueries({ queryKey: ['finance', 'invoices'] });
      queryClient.invalidateQueries({ queryKey: ['finance', 'purchase-orders'] });
      queryClient.invalidateQueries({ queryKey: ['dashboard', 'finance'] });
    },
  });

  const onSubmitUpload = (values: UploadInvoiceValues) => {
    if (!pdfFile) {
      setFileError('A PDF file is required.');
      return;
    }
    if (!pdfFile.name.toLowerCase().endsWith('.pdf')) {
      setFileError('Only PDF files are supported.');
      return;
    }
    if (pdfFile.size === 0) {
      setFileError('Selected PDF file is empty.');
      return;
    }
    if (pdfFile.size > MAX_PDF_BYTES) {
      setFileError('PDF file size must not exceed 10 MB.');
      return;
    }
    setFileError(null);
    uploadMutation.mutate(values);
  };

  return (
    <div className="space-y-6">
      <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
        <div>
          <h1 className="text-xl font-semibold text-slate-900">Invoices</h1>
          <p className="mt-1 text-sm text-slate-600">
            {isAuditor
              ? 'Read-only view of vendor invoices, AI extraction details, and discrepancy records.'
              : 'Review vendor invoices, run AI matching, resolve discrepancies, and verify for payment.'}
          </p>
        </div>
        {!isAuditor && (
          <button
            type="button"
            onClick={() => setShowUpload((v) => !v)}
            className="inline-flex items-center justify-center gap-1.5 rounded-lg bg-indigo-600 px-4 py-2 text-sm font-medium text-white hover:bg-indigo-700"
          >
            <Upload className="h-4 w-4" aria-hidden="true" />
            Upload Invoice
          </button>
        )}
      </div>

      {!isAuditor && showUpload && (
        <form
          onSubmit={handleSubmit(onSubmitUpload)}
          noValidate
          className="rounded-xl border border-slate-200 bg-white p-6 shadow-xs"
        >
          <div className="flex items-center justify-between">
            <h2 className="text-sm font-semibold text-slate-900">Internal Invoice Upload (PDF)</h2>
            <button
              type="button"
              onClick={() => setShowUpload(false)}
              aria-label="Close upload form"
              className="rounded-lg p-1 text-slate-500 hover:bg-slate-100"
            >
              <X className="h-4 w-4" />
            </button>
          </div>

          {uploadMutation.isError && (
            <div role="alert" className="mt-3 flex items-center gap-2 rounded-lg bg-red-50 p-3 text-xs text-red-700">
              <AlertCircle className="h-4 w-4 shrink-0" />
              <span>
                {uploadMutation.error instanceof ApiError
                  ? uploadMutation.error.message
                  : 'Unable to upload invoice.'}
              </span>
            </div>
          )}

          <div className="mt-4 grid grid-cols-1 gap-4 sm:grid-cols-3">
            <div>
              <label htmlFor="inv-num" className="block text-xs font-medium text-slate-700">
                Invoice Number
              </label>
              <input
                id="inv-num"
                type="text"
                {...register('invoiceNumber')}
                className="mt-1 block w-full rounded-lg border border-slate-300 px-3 py-1.5 text-sm"
              />
              {errors.invoiceNumber && <p className="mt-1 text-xs text-red-600">{errors.invoiceNumber.message}</p>}
            </div>

            <div>
              <label htmlFor="inv-po" className="block text-xs font-medium text-slate-700">
                Purchase Order
              </label>
              <select
                id="inv-po"
                {...register('purchaseOrderId')}
                className="mt-1 block w-full rounded-lg border border-slate-300 bg-white px-3 py-1.5 text-sm"
              >
                <option value="">
                  {posQuery.isLoading ? 'Loading purchase orders...' : 'Select an issued purchase order'}
                </option>
                {uploadablePos.map((po) => (
                  <option key={po.id} value={po.id}>
                    {po.poNumber} — {po.vendorName} ({formatCurrencyInr(po.totalAmount)})
                  </option>
                ))}
              </select>
              {!posQuery.isLoading && uploadablePos.length === 0 && (
                <p className="mt-1 text-xs text-amber-700">
                  No purchase orders are currently in SENT or PARTIALLY_BILLED status.
                </p>
              )}
              {errors.purchaseOrderId && (
                <p className="mt-1 text-xs text-red-600">{errors.purchaseOrderId.message}</p>
              )}
            </div>

            <div>
              <label htmlFor="inv-amount" className="block text-xs font-medium text-slate-700">
                Invoice Amount (INR)
              </label>
              <input
                id="inv-amount"
                type="number"
                step="0.01"
                {...register('invoiceAmount')}
                className="mt-1 block w-full rounded-lg border border-slate-300 px-3 py-1.5 text-sm"
              />
              {errors.invoiceAmount && <p className="mt-1 text-xs text-red-600">{errors.invoiceAmount.message}</p>}
            </div>

            <div>
              <label htmlFor="inv-date" className="block text-xs font-medium text-slate-700">
                Invoice Date
              </label>
              <input
                id="inv-date"
                type="date"
                {...register('invoiceDate')}
                className="mt-1 block w-full rounded-lg border border-slate-300 px-3 py-1.5 text-sm"
              />
              {errors.invoiceDate && <p className="mt-1 text-xs text-red-600">{errors.invoiceDate.message}</p>}
            </div>

            <div>
              <label htmlFor="inv-due" className="block text-xs font-medium text-slate-700">
                Due Date (optional)
              </label>
              <input
                id="inv-due"
                type="date"
                {...register('dueDate')}
                className="mt-1 block w-full rounded-lg border border-slate-300 px-3 py-1.5 text-sm"
              />
            </div>

            <div>
              <label htmlFor="inv-tax" className="block text-xs font-medium text-slate-700">
                Tax Amount (INR, optional)
              </label>
              <input
                id="inv-tax"
                type="number"
                step="0.01"
                {...register('taxAmount', {
                  setValueAs: (value: unknown) =>
                    value === '' || value === undefined || value === null ? undefined : Number(value),
                })}
                className="mt-1 block w-full rounded-lg border border-slate-300 px-3 py-1.5 text-sm"
              />
              {errors.taxAmount && <p className="mt-1 text-xs text-red-600">{errors.taxAmount.message}</p>}
            </div>

            <div>
              <label htmlFor="inv-pdf" className="block text-xs font-medium text-slate-700">
                Invoice PDF (max 10MB)
              </label>
              <input
                id="inv-pdf"
                type="file"
                accept="application/pdf,.pdf"
                onChange={(e) => {
                  setPdfFile(e.target.files?.[0] ?? null);
                  setFileError(null);
                }}
                className="mt-1 block w-full text-xs text-slate-600"
              />
              {fileError && <p className="mt-1 text-xs text-red-600">{fileError}</p>}
            </div>
          </div>

          <div className="mt-4 flex justify-end">
            <button
              type="submit"
              disabled={uploadMutation.isPending}
              className="rounded-lg bg-indigo-600 px-4 py-2 text-xs font-medium text-white hover:bg-indigo-700 disabled:opacity-60"
            >
              {uploadMutation.isPending ? 'Uploading...' : 'Register Invoice'}
            </button>
          </div>
        </form>
      )}

      <div className="flex flex-wrap items-end gap-3 rounded-xl border border-slate-200 bg-white p-4 shadow-xs">
        <div>
          <label htmlFor="inv-status-filter" className="block text-xs font-medium text-slate-600">
            Verification Status
          </label>
          <select
            id="inv-status-filter"
            value={status}
            onChange={(e) => {
              setStatus(e.target.value as InvoiceStatus | '');
              setPage(0);
            }}
            className="mt-1 rounded-lg border border-slate-300 bg-white px-3 py-1.5 text-xs text-slate-800"
          >
            <option value="">All Statuses</option>
            {INVOICE_STATUSES.filter(Boolean).map((s) => (
              <option key={s} value={s}>
                {s.replace('_', ' ')}
              </option>
            ))}
          </select>
        </div>

        <div>
          <label htmlFor="inv-vendor-filter" className="block text-xs font-medium text-slate-600">
            Vendor
          </label>
          <select
            id="inv-vendor-filter"
            value={vendorId}
            onChange={(e) => {
              setVendorId(e.target.value);
              setPage(0);
            }}
            className="mt-1 rounded-lg border border-slate-300 bg-white px-3 py-1.5 text-xs text-slate-800"
          >
            <option value="">All Vendors</option>
            {vendorsQuery.data?.map((v) => (
              <option key={v.id} value={v.id}>
                {v.companyName}
              </option>
            ))}
          </select>
        </div>

        <div>
          <label htmlFor="inv-po-filter" className="block text-xs font-medium text-slate-600">
            Purchase Order
          </label>
          <select
            id="inv-po-filter"
            value={purchaseOrderId}
            onChange={(e) => {
              setPurchaseOrderId(e.target.value);
              setPage(0);
            }}
            className="mt-1 rounded-lg border border-slate-300 bg-white px-3 py-1.5 text-xs text-slate-800"
          >
            <option value="">All Purchase Orders</option>
            {allPos.map((po) => (
              <option key={po.id} value={po.id}>
                {po.poNumber} — {po.vendorName}
              </option>
            ))}
          </select>
        </div>
      </div>

      {invoicesQuery.isLoading && <DashboardLoadingState label="Loading invoices..." />}

      {invoicesQuery.isError && (
        <DashboardErrorState
          title="Unable to load invoices"
          message={invoicesQuery.error instanceof ApiError ? invoicesQuery.error.message : 'Failed to load invoices.'}
          onRetry={() => invoicesQuery.refetch()}
        />
      )}

      {invoicesQuery.data && (
        <section className="rounded-xl border border-slate-200 bg-white p-5 shadow-xs">
          {invoicesQuery.data.content.length === 0 ? (
            <EmptyState
              title="No invoices found"
              description="Uploaded vendor invoices will appear here for review and verification."
            />
          ) : (
            <>
              <div className="overflow-x-auto">
                <table className="min-w-full divide-y divide-slate-200 text-left text-sm">
                  <thead>
                    <tr className="text-xs font-medium tracking-wide text-slate-500 uppercase">
                      <th className="py-2.5 pr-4">Invoice #</th>
                      <th className="py-2.5 pr-4">PO #</th>
                      <th className="py-2.5 pr-4">Vendor</th>
                      <th className="py-2.5 pr-4">Invoice Date</th>
                      <th className="py-2.5 pr-4">Due Date</th>
                      <th className="py-2.5 pr-4">Status</th>
                      <th className="py-2.5 text-right">Amount</th>
                    </tr>
                  </thead>
                  <tbody className="divide-y divide-slate-100">
                    {invoicesQuery.data.content.map((inv) => (
                      <tr key={inv.id} className="hover:bg-slate-50">
                        <td className="py-3 pr-4 font-mono text-xs font-medium text-indigo-700">
                          <Link to={`${basePath}/invoices/${inv.id}`} className="hover:underline">
                            {inv.invoiceNumber}
                          </Link>
                        </td>
                        <td className="py-3 pr-4 font-mono text-xs text-slate-600">
                          <Link to={`${basePath}/purchase-orders/${inv.purchaseOrderId}`} className="hover:underline">
                            {poNumberById.get(inv.purchaseOrderId) ?? inv.purchaseOrderId}
                          </Link>
                        </td>
                        <td className="py-3 pr-4 font-medium text-slate-900">{inv.vendorName}</td>
                        <td className="py-3 pr-4 text-slate-600">{formatDate(inv.invoiceDate)}</td>
                        <td className="py-3 pr-4 text-slate-500">{formatDate(inv.dueDate)}</td>
                        <td className="py-3 pr-4">
                          <StatusBadge status={inv.status} />
                        </td>
                        <td className="py-3 text-right font-medium text-slate-900">
                          {formatCurrencyInr(inv.invoiceAmount)}
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>

              <div className="mt-4 flex flex-col items-center justify-between gap-3 border-t border-slate-100 pt-4 text-xs text-slate-600 sm:flex-row">
                <span>
                  Page {invoicesQuery.data.page + 1} of {Math.max(1, invoicesQuery.data.totalPages)} (
                  {invoicesQuery.data.totalElements} total)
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
                    disabled={invoicesQuery.data.last}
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
    </div>
  );
}
