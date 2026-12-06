import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { AlertCircle, ArrowLeft, Check, CheckCircle2, Copy, Link2, RefreshCw, ShieldOff } from 'lucide-react';
import { useState } from 'react';
import { Link, useLocation, useParams } from 'react-router-dom';
import { DashboardErrorState, DashboardLoadingState } from '../../components/common/StatePanels';
import { StatusBadge } from '../../components/common/StatusBadge';
import { useAuth } from '../../hooks/useAuth';
import { formatCurrencyInr, formatDate, formatDateTime } from '../../lib/format';
import { ApiError } from '../../services/apiClient';
import { financeService } from '../../services/financeService';
import type { PurchaseOrderStatus } from '../../types/dashboard';

const NEXT_PO_STATUSES: Record<PurchaseOrderStatus, PurchaseOrderStatus[]> = {
  CREATED: ['SENT', 'CANCELLED'],
  SENT: ['PARTIALLY_BILLED', 'COMPLETED', 'CANCELLED'],
  PARTIALLY_BILLED: ['COMPLETED', 'CANCELLED'],
  COMPLETED: [],
  CANCELLED: [],
};

function toShareableVendorUploadUrl(rawUrl: string | null | undefined): string | null {
  const trimmed = rawUrl?.trim();
  if (!trimmed) return null;

  const match = /(?:^|\/)(?:api\/v1\/)?vendor-upload\/([A-Za-z0-9_-]+)\/?$/.exec(trimmed);
  if (!match) return null;

  return `${window.location.origin}/vendor-upload/${match[1]}`;
}

export function PurchaseOrderDetailsPage() {
  const { poId } = useParams<{ poId: string }>();
  const location = useLocation();
  const queryClient = useQueryClient();
  const { user } = useAuth();
  const isAuditor = user?.role === 'AUDITOR';
  const basePath = isAuditor ? '/auditor' : '/finance';

  const initialMsg = (location.state as { createdMessage?: string } | null)?.createdMessage ?? null;
  const [notice, setNotice] = useState<string | null>(initialMsg);
  const [generatedUrl, setGeneratedUrl] = useState<string | null>(null);
  const [linkError, setLinkError] = useState<string | null>(null);
  const [copyFeedback, setCopyFeedback] = useState<{ type: 'success' | 'error'; message: string } | null>(null);
  const [pendingStatus, setPendingStatus] = useState<PurchaseOrderStatus | null>(null);

  const poQuery = useQuery({
    queryKey: ['finance', 'purchase-orders', 'detail', poId],
    queryFn: () => financeService.getPurchaseOrder(poId!),
    enabled: Boolean(poId),
  });

  const linkQuery = useQuery({
    queryKey: ['finance', 'vendor-upload-link', poId],
    queryFn: () => financeService.getUploadLinkStatus(poId!),
    enabled: Boolean(poId) && !isAuditor,
  });

  const statusMutation = useMutation({
    mutationFn: (nextStatus: PurchaseOrderStatus) => financeService.updatePurchaseOrderStatus(poId!, nextStatus),
    onMutate: () => {
      setNotice(null);
      generateLinkMutation.reset();
      revokeLinkMutation.reset();
    },
    onSuccess: (updated) => {
      setPendingStatus(null);
      setNotice(`Purchase order ${updated.poNumber} updated to ${updated.status}.`);
      queryClient.setQueryData(['finance', 'purchase-orders', 'detail', poId], updated);
      queryClient.invalidateQueries({ queryKey: ['finance', 'purchase-orders'] });
      queryClient.invalidateQueries({ queryKey: ['finance', 'vendor-upload-link', poId] });
      queryClient.invalidateQueries({ queryKey: ['finance', 'approved-purchase-requests'] });
      queryClient.invalidateQueries({ queryKey: ['dashboard', 'finance'] });
    },
  });

  const generateLinkMutation = useMutation({
    mutationFn: (regenerate: boolean) =>
      regenerate ? financeService.regenerateUploadLink(poId!) : financeService.generateUploadLink(poId!),
    onMutate: () => {
      setNotice(null);
      setLinkError(null);
      setCopyFeedback(null);
      statusMutation.reset();
      revokeLinkMutation.reset();
    },
    onSuccess: (res) => {
      const shareableUrl = toShareableVendorUploadUrl(res.uploadUrl);
      if (!shareableUrl) {
        setGeneratedUrl(null);
        setLinkError('Vendor upload link could not be formatted for sharing. Please regenerate the link.');
        queryClient.invalidateQueries({ queryKey: ['finance', 'vendor-upload-link', poId] });
        return;
      }
      setGeneratedUrl(shareableUrl);
      setNotice('Vendor upload link generated. Copy and share it securely with the vendor.');
      queryClient.invalidateQueries({ queryKey: ['finance', 'vendor-upload-link', poId] });
    },
  });

  const revokeLinkMutation = useMutation({
    mutationFn: () => financeService.revokeUploadLink(poId!),
    onMutate: () => {
      setNotice(null);
      setLinkError(null);
      setCopyFeedback(null);
      statusMutation.reset();
      generateLinkMutation.reset();
    },
    onSuccess: () => {
      setGeneratedUrl(null);
      setLinkError(null);
      setCopyFeedback(null);
      setNotice('Vendor upload link revoked.');
      queryClient.invalidateQueries({ queryKey: ['finance', 'vendor-upload-link', poId] });
    },
  });

  const handleCopyLink = async () => {
    if (!generatedUrl) return;
    if (!navigator.clipboard?.writeText) {
      setCopyFeedback({ type: 'error', message: 'Clipboard access is unavailable. Please copy the link manually.' });
      return;
    }
    try {
      await navigator.clipboard.writeText(generatedUrl);
      setCopyFeedback({ type: 'success', message: 'Link copied to clipboard.' });
    } catch {
      setCopyFeedback({ type: 'error', message: 'Failed to copy link. Please copy the link manually.' });
    }
  };

  const actionError = statusMutation.error ?? generateLinkMutation.error ?? revokeLinkMutation.error;

  return (
    <div className="space-y-6">
      <Link
        to={`${basePath}/purchase-orders`}
        className="inline-flex items-center gap-1 text-xs font-medium text-slate-600 hover:text-slate-900"
      >
        <ArrowLeft className="h-3.5 w-3.5" aria-hidden="true" />
        Back to purchase orders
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

      {actionError && (
        <div
          role="alert"
          className="flex items-center gap-2 rounded-xl border border-red-200 bg-red-50 p-4 text-sm text-red-700"
        >
          <AlertCircle className="h-4 w-4 shrink-0" aria-hidden="true" />
          <span>{actionError instanceof ApiError ? actionError.message : 'Action failed.'}</span>
        </div>
      )}

      {poQuery.isLoading && <DashboardLoadingState label="Loading purchase order..." />}

      {poQuery.isError && (
        <DashboardErrorState
          title="Unable to load purchase order"
          message={poQuery.error instanceof ApiError ? poQuery.error.message : 'Failed to load purchase order.'}
          onRetry={() => poQuery.refetch()}
        />
      )}

      {poQuery.data && (
        <>
          <section className="rounded-xl border border-slate-200 bg-white p-6 shadow-xs">
            <div className="flex flex-col gap-4 sm:flex-row sm:items-start sm:justify-between">
              <div>
                <div className="flex flex-wrap items-center gap-3">
                  <h1 className="text-xl font-semibold text-slate-900">{poQuery.data.poNumber}</h1>
                  <StatusBadge status={poQuery.data.status} />
                </div>
                <p className="mt-1 text-sm text-slate-600">
                  Vendor: <span className="font-medium text-slate-900">{poQuery.data.vendorName}</span> ·
                  Request: <span className="font-mono text-xs">{poQuery.data.requestNumber}</span>
                </p>
                {(poQuery.data.replacesPurchaseOrderId || poQuery.data.replacedByPurchaseOrderId) && (
                  <p className="mt-1 text-xs text-slate-600">
                    {poQuery.data.replacesPurchaseOrderId && (
                      <span>
                        Replaces cancelled PO:{' '}
                        <Link
                          to={`${basePath}/purchase-orders/${poQuery.data.replacesPurchaseOrderId}`}
                          className="font-mono font-medium text-indigo-700 hover:underline"
                        >
                          {poQuery.data.replacesPoNumber ?? poQuery.data.replacesPurchaseOrderId}
                        </Link>
                      </span>
                    )}
                    {poQuery.data.replacesPurchaseOrderId && poQuery.data.replacedByPurchaseOrderId && ' · '}
                    {poQuery.data.replacedByPurchaseOrderId && (
                      <span>
                        Replaced by:{' '}
                        <Link
                          to={`${basePath}/purchase-orders/${poQuery.data.replacedByPurchaseOrderId}`}
                          className="font-mono font-medium text-indigo-700 hover:underline"
                        >
                          {poQuery.data.replacedByPoNumber ?? poQuery.data.replacedByPurchaseOrderId}
                        </Link>
                      </span>
                    )}
                  </p>
                )}
              </div>

              {!isAuditor && (
                <div className="flex flex-wrap items-center gap-2">
                  {poQuery.data.status === 'CANCELLED' && !poQuery.data.replacedByPurchaseOrderId && (
                    <Link
                      to={`/finance/purchase-orders/new?purchaseRequestId=${poQuery.data.purchaseRequestId}&replacesPoId=${poQuery.data.id}`}
                      className="rounded-lg bg-indigo-600 px-3 py-1.5 text-xs font-medium text-white hover:bg-indigo-700"
                    >
                      Create Replacement PO
                    </Link>
                  )}
                  {NEXT_PO_STATUSES[poQuery.data.status].map((next) => (
                    <button
                      key={next}
                      type="button"
                      disabled={statusMutation.isPending}
                      onClick={() => setPendingStatus(next)}
                      className={`rounded-lg px-3 py-1.5 text-xs font-medium ${
                        next === 'CANCELLED'
                          ? 'border border-red-300 bg-white text-red-700 hover:bg-red-50'
                          : 'bg-indigo-600 text-white hover:bg-indigo-700'
                      }`}
                    >
                      Mark {next.replace('_', ' ')}
                    </button>
                  ))}
                </div>
              )}
            </div>

            <dl className="mt-6 grid grid-cols-1 gap-4 border-t border-slate-100 pt-5 text-sm sm:grid-cols-2 lg:grid-cols-4">
              <div>
                <dt className="text-xs font-medium text-slate-500">Order Date</dt>
                <dd className="mt-1 text-slate-800">{formatDate(poQuery.data.orderDate)}</dd>
              </div>
              <div>
                <dt className="text-xs font-medium text-slate-500">Subtotal</dt>
                <dd className="mt-1 text-slate-800">{formatCurrencyInr(poQuery.data.subtotal)}</dd>
              </div>
              <div>
                <dt className="text-xs font-medium text-slate-500">Tax</dt>
                <dd className="mt-1 text-slate-800">{formatCurrencyInr(poQuery.data.taxAmount)}</dd>
              </div>
              <div>
                <dt className="text-xs font-medium text-slate-500">Grand Total</dt>
                <dd className="mt-1 font-semibold text-slate-900">
                  {formatCurrencyInr(poQuery.data.totalAmount)}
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
                    <th className="py-2.5 pr-4 text-right">Qty</th>
                    <th className="py-2.5 pr-4 text-right">Unit Price</th>
                    <th className="py-2.5 pr-4 text-right">Tax %</th>
                    <th className="py-2.5 pr-4 text-right">Tax</th>
                    <th className="py-2.5 text-right">Line Total</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-100">
                  {poQuery.data.items.map((item) => (
                    <tr key={item.id}>
                      <td className="py-3 pr-4 font-medium text-slate-900">{item.itemName}</td>
                      <td className="py-3 pr-4 text-right text-slate-700">{item.quantity}</td>
                      <td className="py-3 pr-4 text-right text-slate-700">
                        {formatCurrencyInr(item.unitPrice)}
                      </td>
                      <td className="py-3 pr-4 text-right text-slate-600">{item.taxRate}%</td>
                      <td className="py-3 pr-4 text-right text-slate-600">
                        {formatCurrencyInr(item.taxAmount)}
                      </td>
                      <td className="py-3 text-right font-medium text-slate-900">
                        {formatCurrencyInr(item.lineTotal)}
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          </section>

          {!isAuditor && (
            <section className="rounded-xl border border-slate-200 bg-white p-6 shadow-xs">
              <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
                <div>
                  <h2 className="text-sm font-semibold text-slate-900">Vendor Invoice Upload Link</h2>
                  <p className="mt-1 text-xs text-slate-500">
                    Status:{' '}
                    {linkQuery.isLoading ? (
                      <span className="font-medium text-slate-700">Checking...</span>
                    ) : linkQuery.isError ? (
                      <span className="inline-flex items-center gap-2 text-red-700">
                        <span>
                          {linkQuery.error instanceof ApiError
                            ? linkQuery.error.message
                            : 'Unable to check upload link status.'}
                        </span>
                        <button
                          type="button"
                          onClick={() => linkQuery.refetch()}
                          className="font-medium text-indigo-700 underline hover:text-indigo-800"
                        >
                          Retry
                        </button>
                      </span>
                    ) : (
                      <>
                        <span className="font-medium text-slate-800">{linkQuery.data?.status ?? 'NONE'}</span>
                        {linkQuery.data?.expiresAt && ` · Expires ${formatDateTime(linkQuery.data.expiresAt)}`}
                      </>
                    )}
                  </p>
                  {poQuery.data.status === 'CREATED' && (
                    <p className="mt-1.5 text-xs text-amber-700">
                      Issue this purchase order (mark as SENT) before generating a vendor upload link or uploading invoices.
                    </p>
                  )}
                  {(poQuery.data.status === 'COMPLETED' || poQuery.data.status === 'CANCELLED') && (
                    <p className="mt-1.5 text-xs text-slate-500">
                      This purchase order is {poQuery.data.status.toLowerCase()} and no longer accepts vendor invoice uploads.
                    </p>
                  )}
                </div>
                {(poQuery.data.status === 'SENT' || poQuery.data.status === 'PARTIALLY_BILLED') &&
                  !linkQuery.isLoading && (
                    <div className="flex flex-wrap items-center gap-2">
                      {linkQuery.data?.status === 'ACTIVE' ? (
                        <>
                          <button
                            type="button"
                            disabled={generateLinkMutation.isPending}
                            onClick={() => generateLinkMutation.mutate(true)}
                            className="inline-flex items-center gap-1.5 rounded-lg border border-slate-300 bg-white px-3 py-1.5 text-xs font-medium text-slate-700 hover:bg-slate-50"
                          >
                            <RefreshCw className="h-3.5 w-3.5" aria-hidden="true" />
                            Regenerate
                          </button>
                          <button
                            type="button"
                            disabled={revokeLinkMutation.isPending}
                            onClick={() => revokeLinkMutation.mutate()}
                            className="inline-flex items-center gap-1.5 rounded-lg border border-red-300 bg-white px-3 py-1.5 text-xs font-medium text-red-700 hover:bg-red-50"
                          >
                            <ShieldOff className="h-3.5 w-3.5" aria-hidden="true" />
                            Revoke
                          </button>
                        </>
                      ) : (
                        <button
                          type="button"
                          disabled={generateLinkMutation.isPending}
                          onClick={() => generateLinkMutation.mutate(false)}
                          className="inline-flex items-center gap-1.5 rounded-lg bg-indigo-600 px-3 py-1.5 text-xs font-medium text-white hover:bg-indigo-700"
                        >
                          <Link2 className="h-3.5 w-3.5" aria-hidden="true" />
                          Generate Upload Link
                        </button>
                      )}
                    </div>
                  )}
              </div>

              {linkError && (
                <div
                  role="alert"
                  className="mt-4 flex items-center gap-2 rounded-lg border border-rose-200 bg-rose-50 px-3 py-2 text-xs text-rose-700"
                >
                  <AlertCircle className="h-4 w-4 shrink-0" />
                  <span>{linkError}</span>
                </div>
              )}
              {generatedUrl && (
                <div className="mt-4 space-y-2 rounded-lg border border-slate-200 bg-slate-50 p-3">
                  <div className="flex flex-col gap-2 sm:flex-row sm:items-center sm:justify-between">
                    <div className="font-mono text-xs break-all text-slate-800">{generatedUrl}</div>
                    <button
                      type="button"
                      onClick={handleCopyLink}
                      className="inline-flex shrink-0 items-center justify-center gap-1.5 rounded-lg border border-slate-300 bg-white px-3 py-1.5 text-xs font-medium text-slate-700 hover:bg-slate-100"
                    >
                      {copyFeedback?.type === 'success' ? (
                        <Check className="h-3.5 w-3.5 text-emerald-600" />
                      ) : (
                        <Copy className="h-3.5 w-3.5" />
                      )}
                      {copyFeedback?.type === 'success' ? 'Copied' : 'Copy Link'}
                    </button>
                  </div>
                  {copyFeedback && (
                    <p
                      role={copyFeedback.type === 'error' ? 'alert' : 'status'}
                      className={`text-xs ${copyFeedback.type === 'error' ? 'text-rose-700' : 'text-emerald-700'}`}
                    >
                      {copyFeedback.message}
                    </p>
                  )}
                </div>
              )}
            </section>
          )}
        </>
      )}

      {pendingStatus && poQuery.data && (
        <div
          className="fixed inset-0 z-50 flex items-center justify-center bg-slate-900/40 p-4"
          role="dialog"
          aria-modal="true"
          aria-labelledby="po-status-modal-title"
          onKeyDown={(e) => {
            if (e.key === 'Escape' && !statusMutation.isPending) setPendingStatus(null);
          }}
        >
          <div className="w-full max-w-md rounded-xl border border-slate-200 bg-white p-6 shadow-lg">
            <h2 id="po-status-modal-title" className="text-base font-semibold text-slate-900">
              Confirm Status Change
            </h2>
            <p className="mt-2 text-sm text-slate-600">
              Transition <span className="font-mono font-medium">{poQuery.data.poNumber}</span> to{' '}
              <span className="font-medium text-slate-900">{pendingStatus}</span>?
            </p>
            {statusMutation.error && (
              <div role="alert" className="mt-3 rounded-lg border border-red-200 bg-red-50 p-3 text-xs text-red-700">
                {statusMutation.error instanceof ApiError ? statusMutation.error.message : 'Unable to update purchase order status.'}
              </div>
            )}
            <div className="mt-5 flex justify-end gap-2.5">
              <button
                type="button"
                disabled={statusMutation.isPending}
                onClick={() => setPendingStatus(null)}
                className="rounded-lg border border-slate-300 bg-white px-3.5 py-2 text-xs font-medium text-slate-700 hover:bg-slate-50"
              >
                Cancel
              </button>
              <button
                type="button"
                disabled={statusMutation.isPending}
                onClick={() => statusMutation.mutate(pendingStatus)}
                className="rounded-lg bg-indigo-600 px-3.5 py-2 text-xs font-medium text-white hover:bg-indigo-700 disabled:opacity-60"
              >
                {statusMutation.isPending ? 'Updating...' : 'Confirm'}
              </button>
            </div>
          </div>
        </div>
      )}
    </div>
  );
}
