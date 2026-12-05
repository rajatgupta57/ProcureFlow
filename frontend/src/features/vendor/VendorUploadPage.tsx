import { zodResolver } from '@hookform/resolvers/zod';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import {
  AlertCircle,
  CheckCircle2,
  FileText,
  Lock,
  ShieldAlert,
  Trash2,
  UploadCloud,
} from 'lucide-react';
import { useRef, useState } from 'react';
import { useForm } from 'react-hook-form';
import { useParams } from 'react-router-dom';
import { z } from 'zod';
import { BrandLogo } from '../../components/common/BrandLogo';
import { DashboardLoadingState, EmptyState } from '../../components/common/StatePanels';
import { StatusBadge } from '../../components/common/StatusBadge';
import { ThemeToggle } from '../../components/common/ThemeToggle';
import { formatCurrencyInr, formatDate, formatDateTime, localTodayIso } from '../../lib/format';
import { ApiError } from '../../services/apiClient';
import { vendorUploadService } from '../../services/vendorUploadService';
import type { InvoiceResponse } from '../../types/vendorUpload';

const MAX_PDF_BYTES = 10 * 1024 * 1024;

const submissionSchema = z
  .object({
    invoiceNumber: z.string().trim().min(1, 'Invoice number is required').max(100, 'Max 100 characters'),
    invoiceDate: z.string().min(1, 'Invoice date is required'),
    dueDate: z.string().optional(),
    invoiceAmount: z.coerce.number().min(0.01, 'Invoice amount must be at least 0.01'),
    taxAmount: z.coerce.number().min(0, 'Tax amount cannot be negative').optional(),
  })
  .refine((data) => !data.dueDate || data.dueDate >= data.invoiceDate, {
    message: 'Due date cannot be before invoice date',
    path: ['dueDate'],
  });

type SubmissionValues = z.infer<typeof submissionSchema>;

export function VendorUploadPage() {
  const { token = '' } = useParams<{ token: string }>();
  const queryClient = useQueryClient();
  const fileInputRef = useRef<HTMLInputElement | null>(null);

  const [selectedFile, setSelectedFile] = useState<File | null>(null);
  const [fileError, setFileError] = useState<string | null>(null);
  const [isDragging, setIsDragging] = useState(false);
  const [uploadProgress, setUploadProgress] = useState<number | null>(null);
  const [submittedInvoices, setSubmittedInvoices] = useState<InvoiceResponse[]>([]);
  const [lastSuccessMessage, setLastSuccessMessage] = useState<string | null>(null);

  const linkQuery = useQuery({
    queryKey: ['vendor-upload-link', token],
    queryFn: () => vendorUploadService.validateLink(token),
    enabled: Boolean(token),
    retry: false,
  });

  const {
    register,
    handleSubmit,
    reset,
    formState: { errors },
  } = useForm<SubmissionValues>({
    resolver: zodResolver(submissionSchema),
    defaultValues: {
      invoiceNumber: '',
      invoiceDate: localTodayIso(),
      dueDate: '',
      invoiceAmount: 0,
      taxAmount: undefined,
    },
  });

  const uploadMutation = useMutation({
    mutationFn: (values: SubmissionValues) => {
      if (!selectedFile) throw new Error('Invoice PDF file is required.');
      return vendorUploadService.uploadInvoice(
        token,
        {
          invoiceNumber: values.invoiceNumber.trim(),
          invoiceDate: values.invoiceDate,
          dueDate: values.dueDate || undefined,
          invoiceAmount: values.invoiceAmount,
          taxAmount: values.taxAmount,
        },
        selectedFile,
        setUploadProgress,
      );
    },
    onSuccess: (created) => {
      setSubmittedInvoices((prev) => [created, ...prev]);
      setLastSuccessMessage(`Invoice ${created.invoiceNumber} uploaded successfully.`);
      setSelectedFile(null);
      setFileError(null);
      setUploadProgress(null);
      if (fileInputRef.current) fileInputRef.current.value = '';
      reset({
        invoiceNumber: '',
        invoiceDate: localTodayIso(),
        dueDate: '',
        invoiceAmount: 0,
        taxAmount: undefined,
      });
      queryClient.invalidateQueries({ queryKey: ['vendor-upload-link', token] });
    },
    onError: () => {
      setUploadProgress(null);
    },
  });

  const validateAndSelectFile = (file: File | null) => {
    if (!file) {
      setSelectedFile(null);
      return;
    }
    if (!file.name.toLowerCase().endsWith('.pdf')) {
      setFileError('Only PDF files (.pdf) are accepted.');
      setSelectedFile(null);
      return;
    }
    if (file.size === 0) {
      setFileError('Uploaded PDF file cannot be empty.');
      setSelectedFile(null);
      return;
    }
    if (file.size > MAX_PDF_BYTES) {
      setFileError('Invoice PDF must not exceed 10 MB.');
      setSelectedFile(null);
      return;
    }
    setFileError(null);
    setSelectedFile(file);
  };

  const onSubmit = (values: SubmissionValues) => {
    setLastSuccessMessage(null);
    if (!selectedFile) {
      setFileError('Invoice PDF file is required.');
      return;
    }
    uploadMutation.mutate(values);
  };

  const isLinkActive = linkQuery.data?.status === 'ACTIVE';

  return (
    <div className="min-h-screen bg-[var(--background)] text-[var(--foreground)]">
      <header className="border-b border-[var(--border)] bg-[var(--surface)]">
        <div className="mx-auto flex h-16 max-w-4xl items-center justify-between px-4 sm:px-6">
          <div className="flex items-center gap-3">
            <BrandLogo variant="full" />
            <span className="hidden border-l border-[var(--border)] pl-3 text-xs text-[var(--muted-foreground)] sm:inline">
              Secure Vendor Invoice Portal
            </span>
          </div>
          <div className="flex items-center gap-2.5">
            <span className="inline-flex items-center gap-1 rounded-md bg-[var(--surface-muted)] px-2.5 py-1 text-xs font-medium text-[var(--muted-foreground)]">
              <Lock className="h-3 w-3" aria-hidden="true" />
              Tokenized Upload
            </span>
            <ThemeToggle />
          </div>
        </div>
      </header>

      <main className="mx-auto max-w-4xl px-4 py-8 sm:px-6">
        {linkQuery.isLoading && <DashboardLoadingState label="Verifying upload link..." />}

        {(linkQuery.isError || (linkQuery.data && !isLinkActive)) && (
          <section
            role="alert"
            className="mx-auto max-w-lg rounded-xl border border-slate-200 bg-white p-8 text-center shadow-xs"
          >
            <div className="mx-auto mb-4 flex h-12 w-12 items-center justify-center rounded-full bg-amber-50 text-amber-600">
              <ShieldAlert className="h-6 w-6" aria-hidden="true" />
            </div>
            <h1 className="text-lg font-semibold text-slate-900">Upload Link Unavailable</h1>
            <p className="mt-2 text-sm text-slate-600">
              {linkQuery.error instanceof ApiError
                ? linkQuery.error.message
                : 'This upload link is invalid, expired, revoked, or the associated purchase order is closed or cancelled.'}
            </p>
            <p className="mt-3 text-xs text-slate-500">
              Contact the buyer&apos;s Finance team if you need a new upload link.
            </p>
          </section>
        )}

        {linkQuery.data && isLinkActive && (
          <div className="space-y-6">
            <section className="rounded-xl border border-slate-200 bg-white p-6 shadow-xs">
              <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
                <div>
                  <h1 className="text-xl font-semibold text-slate-900">Submit Vendor Invoice</h1>
                  <p className="mt-1 text-sm text-slate-600">
                    Upload one or more PDF invoices for this Purchase Order using this reusable link.
                  </p>
                </div>
                <StatusBadge status={linkQuery.data.status} />
              </div>

              <dl className="mt-5 grid grid-cols-1 gap-4 border-t border-slate-100 pt-4 text-xs sm:grid-cols-2 lg:grid-cols-4">
                <div>
                  <dt className="font-medium text-slate-500">Purchase Order</dt>
                  <dd className="mt-1 font-mono font-semibold text-slate-900">
                    {linkQuery.data.poNumber ?? '—'}
                  </dd>
                </div>
                <div>
                  <dt className="font-medium text-slate-500">Vendor</dt>
                  <dd className="mt-1 font-medium text-slate-900">
                    {linkQuery.data.vendorName ?? '—'}
                  </dd>
                </div>
                <div>
                  <dt className="font-medium text-slate-500">PO Total Amount</dt>
                  <dd className="mt-1 font-semibold text-slate-900">
                    {linkQuery.data.poTotalAmount !== null && linkQuery.data.poTotalAmount !== undefined
                      ? formatCurrencyInr(linkQuery.data.poTotalAmount)
                      : '—'}
                  </dd>
                </div>
                <div>
                  <dt className="font-medium text-slate-500">Link Expires</dt>
                  <dd className="mt-1 text-slate-800">{formatDateTime(linkQuery.data.expiresAt)}</dd>
                </div>
                <div className="sm:col-span-2 lg:col-span-4">
                  <dt className="font-medium text-slate-500">Purchase Order Reference</dt>
                  <dd className="mt-1 font-mono text-slate-700">{linkQuery.data.purchaseOrderId}</dd>
                </div>
              </dl>
            </section>

            {lastSuccessMessage && (
              <div
                role="status"
                className="flex items-center gap-2 rounded-xl border border-emerald-200 bg-emerald-50 p-4 text-sm text-emerald-800"
              >
                <CheckCircle2 className="h-4 w-4 shrink-0 text-emerald-600" aria-hidden="true" />
                <span>{lastSuccessMessage} You can submit another invoice below if billing in phases.</span>
              </div>
            )}

            {uploadMutation.isError && (
              <div
                role="alert"
                className="flex items-center gap-2 rounded-xl border border-red-200 bg-red-50 p-4 text-sm text-red-700"
              >
                <AlertCircle className="h-4 w-4 shrink-0" aria-hidden="true" />
                <span>
                  {uploadMutation.error instanceof ApiError
                    ? uploadMutation.error.message
                    : 'Unable to upload invoice.'}
                </span>
              </div>
            )}

            <form
              onSubmit={handleSubmit(onSubmit)}
              noValidate
              className="rounded-xl border border-slate-200 bg-white p-6 shadow-xs"
            >
              <h2 className="text-sm font-semibold text-slate-900">Invoice Details & PDF</h2>

              <div className="mt-4 grid grid-cols-1 gap-4 sm:grid-cols-2">
                <div>
                  <label htmlFor="vu-number" className="block text-xs font-medium text-slate-700">
                    Invoice Number
                  </label>
                  <input
                    id="vu-number"
                    type="text"
                    placeholder="e.g., INV-2026-0042"
                    {...register('invoiceNumber')}
                    className="mt-1 block w-full rounded-lg border border-slate-300 px-3 py-2 text-sm text-slate-900 focus:border-indigo-600 focus:outline-none"
                  />
                  {errors.invoiceNumber && (
                    <p className="mt-1 text-xs text-red-600">{errors.invoiceNumber.message}</p>
                  )}
                </div>

                <div>
                  <label htmlFor="vu-amount" className="block text-xs font-medium text-slate-700">
                    Invoice Amount (INR)
                  </label>
                  <input
                    id="vu-amount"
                    type="number"
                    step="0.01"
                    {...register('invoiceAmount')}
                    className="mt-1 block w-full rounded-lg border border-slate-300 px-3 py-2 text-sm text-slate-900 focus:border-indigo-600 focus:outline-none"
                  />
                  {errors.invoiceAmount && (
                    <p className="mt-1 text-xs text-red-600">{errors.invoiceAmount.message}</p>
                  )}
                </div>

                <div>
                  <label htmlFor="vu-date" className="block text-xs font-medium text-slate-700">
                    Invoice Date
                  </label>
                  <input
                    id="vu-date"
                    type="date"
                    {...register('invoiceDate')}
                    className="mt-1 block w-full rounded-lg border border-slate-300 px-3 py-2 text-sm text-slate-900 focus:border-indigo-600 focus:outline-none"
                  />
                  {errors.invoiceDate && (
                    <p className="mt-1 text-xs text-red-600">{errors.invoiceDate.message}</p>
                  )}
                </div>

                <div>
                  <label htmlFor="vu-due" className="block text-xs font-medium text-slate-700">
                    Due Date (optional)
                  </label>
                  <input
                    id="vu-due"
                    type="date"
                    {...register('dueDate')}
                    className="mt-1 block w-full rounded-lg border border-slate-300 px-3 py-2 text-sm text-slate-900 focus:border-indigo-600 focus:outline-none"
                  />
                  {errors.dueDate && (
                    <p className="mt-1 text-xs text-red-600">{errors.dueDate.message}</p>
                  )}
                </div>

                <div>
                  <label htmlFor="vu-tax" className="block text-xs font-medium text-slate-700">
                    Tax Amount (INR, optional)
                  </label>
                  <input
                    id="vu-tax"
                    type="number"
                    step="0.01"
                    {...register('taxAmount', {
                      setValueAs: (value: unknown) =>
                        value === '' || value === undefined || value === null ? undefined : Number(value),
                    })}
                    className="mt-1 block w-full rounded-lg border border-slate-300 px-3 py-2 text-sm text-slate-900 focus:border-indigo-600 focus:outline-none"
                  />
                  {errors.taxAmount && (
                    <p className="mt-1 text-xs text-red-600">{errors.taxAmount.message}</p>
                  )}
                </div>
              </div>

              <div className="mt-5">
                <label htmlFor="vu-file" className="block text-xs font-medium text-slate-700">
                  Invoice PDF Document
                </label>
                <div
                  onDragOver={(e) => {
                    e.preventDefault();
                    setIsDragging(true);
                  }}
                  onDragLeave={() => setIsDragging(false)}
                  onDrop={(e) => {
                    e.preventDefault();
                    setIsDragging(false);
                    const file = e.dataTransfer.files?.[0] ?? null;
                    validateAndSelectFile(file);
                  }}
                  className={`mt-1.5 flex flex-col items-center justify-center rounded-xl border-2 border-dashed px-4 py-6 text-center transition ${
                    isDragging ? 'border-indigo-600 bg-indigo-50/50' : 'border-slate-300 bg-slate-50/60'
                  }`}
                >
                  <UploadCloud className="h-7 w-7 text-slate-400" aria-hidden="true" />
                  <p className="mt-2 text-sm text-slate-700">
                    Drag and drop your PDF here, or{' '}
                    <label
                      htmlFor="vu-file"
                      className="cursor-pointer font-medium text-indigo-600 hover:underline"
                    >
                      browse
                    </label>
                  </p>
                  <p className="mt-1 text-xs text-slate-500">PDF only (.pdf), maximum size 10 MB</p>
                  <input
                    ref={fileInputRef}
                    id="vu-file"
                    type="file"
                    accept="application/pdf,.pdf"
                    onChange={(e) => validateAndSelectFile(e.target.files?.[0] ?? null)}
                    className="sr-only"
                  />
                </div>

                {selectedFile && (
                  <div className="mt-3 flex items-center justify-between rounded-lg border border-slate-200 bg-slate-50 px-3 py-2 text-xs">
                    <div className="flex items-center gap-2 text-slate-800">
                      <FileText className="h-4 w-4 text-indigo-600" aria-hidden="true" />
                      <span className="font-medium">{selectedFile.name}</span>
                      <span className="text-slate-500">
                        ({(selectedFile.size / 1024).toFixed(1)} KB)
                      </span>
                    </div>
                    <button
                      type="button"
                      onClick={() => {
                        setSelectedFile(null);
                        if (fileInputRef.current) fileInputRef.current.value = '';
                      }}
                      aria-label="Remove selected file"
                      className="rounded p-1 text-slate-500 hover:bg-red-50 hover:text-red-600"
                    >
                      <Trash2 className="h-4 w-4" aria-hidden="true" />
                    </button>
                  </div>
                )}

                {fileError && <p className="mt-1.5 text-xs text-red-600">{fileError}</p>}
              </div>

              <div className="mt-6 flex items-center justify-between border-t border-slate-100 pt-4">
                <span className="text-xs text-slate-500">
                  {uploadMutation.isPending && uploadProgress !== null
                    ? `Uploading (${uploadProgress}%)...`
                    : 'All monetary values are in INR.'}
                </span>
                <button
                  type="submit"
                  disabled={uploadMutation.isPending}
                  className="rounded-lg bg-indigo-600 px-4 py-2 text-sm font-medium text-white hover:bg-indigo-700 disabled:opacity-60"
                >
                  {uploadMutation.isPending ? 'Uploading...' : 'Submit Invoice'}
                </button>
              </div>
            </form>

            <section className="rounded-xl border border-slate-200 bg-white p-6 shadow-xs">
              <h2 className="text-sm font-semibold text-slate-900">Prior Invoices for This Purchase Order</h2>
              <div className="mt-3">
                {(linkQuery.data.priorInvoices ?? []).length === 0 ? (
                  <EmptyState
                    title="No prior invoices submitted"
                    description="Invoices submitted against this purchase order will appear here."
                  />
                ) : (
                  <div className="overflow-x-auto">
                    <table className="min-w-full divide-y divide-slate-200 text-left text-sm">
                      <thead>
                        <tr className="text-xs font-medium tracking-wide text-slate-500 uppercase">
                          <th className="py-2 pr-4">Invoice #</th>
                          <th className="py-2 pr-4">Invoice Date</th>
                          <th className="py-2 pr-4">Status</th>
                          <th className="py-2 text-right">Amount</th>
                        </tr>
                      </thead>
                      <tbody className="divide-y divide-slate-100">
                        {(linkQuery.data.priorInvoices ?? []).map((inv) => (
                          <tr key={`${inv.invoiceNumber}-${inv.invoiceDate}`}>
                            <td className="py-2.5 pr-4 font-mono text-xs font-medium text-slate-900">
                              {inv.invoiceNumber}
                            </td>
                            <td className="py-2.5 pr-4 text-xs text-slate-600">{formatDate(inv.invoiceDate)}</td>
                            <td className="py-2.5 pr-4">
                              <StatusBadge status={inv.status} />
                            </td>
                            <td className="py-2.5 text-right font-medium text-slate-900">
                              {formatCurrencyInr(inv.invoiceAmount)}
                            </td>
                          </tr>
                        ))}
                      </tbody>
                    </table>
                  </div>
                )}
              </div>
            </section>

            {submittedInvoices.length > 0 && (
              <section className="rounded-xl border border-slate-200 bg-white p-6 shadow-xs">
                <h2 className="text-sm font-semibold text-slate-900">Submitted in This Session</h2>
                <div className="mt-3 overflow-x-auto">
                  <table className="min-w-full divide-y divide-slate-200 text-left text-sm">
                    <thead>
                      <tr className="text-xs font-medium tracking-wide text-slate-500 uppercase">
                        <th className="py-2 pr-4">Invoice #</th>
                        <th className="py-2 pr-4">File</th>
                        <th className="py-2 pr-4">Date</th>
                        <th className="py-2 pr-4">Status</th>
                        <th className="py-2 text-right">Amount</th>
                      </tr>
                    </thead>
                    <tbody className="divide-y divide-slate-100">
                      {submittedInvoices.map((inv) => (
                        <tr key={inv.id}>
                          <td className="py-2.5 pr-4 font-mono text-xs font-medium text-slate-900">
                            {inv.invoiceNumber}
                          </td>
                          <td className="py-2.5 pr-4 text-xs text-slate-600">{inv.fileName}</td>
                          <td className="py-2.5 pr-4 text-xs text-slate-600">{formatDate(inv.invoiceDate)}</td>
                          <td className="py-2.5 pr-4">
                            <StatusBadge status={inv.status} />
                          </td>
                          <td className="py-2.5 text-right font-medium text-slate-900">
                            {formatCurrencyInr(inv.invoiceAmount)}
                          </td>
                        </tr>
                      ))}
                    </tbody>
                  </table>
                </div>
              </section>
            )}
          </div>
        )}
      </main>
    </div>
  );
}
