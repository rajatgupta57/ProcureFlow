import { useQuery } from '@tanstack/react-query';
import { ChevronLeft, ChevronRight, Plus } from 'lucide-react';
import { useState } from 'react';
import { Link } from 'react-router-dom';
import { DashboardErrorState, DashboardLoadingState, EmptyState } from '../../components/common/StatePanels';
import { StatusBadge } from '../../components/common/StatusBadge';
import { useAuth } from '../../hooks/useAuth';
import { formatCurrencyInr, formatDate } from '../../lib/format';
import { ApiError } from '../../services/apiClient';
import { financeService } from '../../services/financeService';
import type { PurchaseOrderStatus } from '../../types/dashboard';

const PO_STATUSES: Array<PurchaseOrderStatus | ''> = [
  '',
  'CREATED',
  'SENT',
  'PARTIALLY_BILLED',
  'COMPLETED',
  'CANCELLED',
];

export function PurchaseOrdersListPage() {
  const { user } = useAuth();
  const isAuditor = user?.role === 'AUDITOR';
  const basePath = isAuditor ? '/auditor' : '/finance';
  const [status, setStatus] = useState<PurchaseOrderStatus | ''>('');
  const [vendorId, setVendorId] = useState('');
  const [page, setPage] = useState(0);

  const vendorsQuery = useQuery({
    queryKey: ['finance', 'vendors'],
    queryFn: () => financeService.listVendors(),
  });

  const posQuery = useQuery({
    queryKey: ['finance', 'purchase-orders', status, vendorId, page],
    queryFn: () =>
      financeService.listPurchaseOrders({
        status: status || undefined,
        vendorId: vendorId || undefined,
        page,
        size: 10,
      }),
  });

  return (
    <div className="space-y-6">
      <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
        <div>
          <h1 className="text-xl font-semibold text-slate-900">Purchase Orders</h1>
          <p className="mt-1 text-sm text-slate-600">
            {isAuditor
              ? 'Read-only view of commercial purchase orders with vendors.'
              : 'Create, issue, and track commercial purchase orders with vendors.'}
          </p>
        </div>
        {!isAuditor && (
          <Link
            to="/finance/purchase-orders/new"
            className="inline-flex items-center justify-center gap-1.5 rounded-lg bg-indigo-600 px-4 py-2 text-sm font-medium text-white hover:bg-indigo-700"
          >
            <Plus className="h-4 w-4" aria-hidden="true" />
            New Purchase Order
          </Link>
        )}
      </div>

      <div className="flex flex-wrap items-end gap-3 rounded-xl border border-slate-200 bg-white p-4 shadow-xs">
        <div>
          <label htmlFor="po-status-filter" className="block text-xs font-medium text-slate-600">
            Status
          </label>
          <select
            id="po-status-filter"
            value={status}
            onChange={(e) => {
              setStatus(e.target.value as PurchaseOrderStatus | '');
              setPage(0);
            }}
            className="mt-1 rounded-lg border border-slate-300 bg-white px-3 py-1.5 text-xs text-slate-800 focus:border-indigo-600 focus:outline-none"
          >
            <option value="">All Statuses</option>
            {PO_STATUSES.filter(Boolean).map((s) => (
              <option key={s} value={s}>
                {s.replace('_', ' ')}
              </option>
            ))}
          </select>
        </div>

        <div>
          <label htmlFor="po-vendor-filter" className="block text-xs font-medium text-slate-600">
            Vendor
          </label>
          <select
            id="po-vendor-filter"
            value={vendorId}
            onChange={(e) => {
              setVendorId(e.target.value);
              setPage(0);
            }}
            className="mt-1 rounded-lg border border-slate-300 bg-white px-3 py-1.5 text-xs text-slate-800 focus:border-indigo-600 focus:outline-none"
          >
            <option value="">All Vendors</option>
            {vendorsQuery.data?.map((v) => (
              <option key={v.id} value={v.id}>
                {v.companyName}
              </option>
            ))}
          </select>
        </div>
      </div>

      {posQuery.isLoading && <DashboardLoadingState label="Loading purchase orders..." />}

      {posQuery.isError && (
        <DashboardErrorState
          title="Unable to load purchase orders"
          message={posQuery.error instanceof ApiError ? posQuery.error.message : 'Failed to load purchase orders.'}
          onRetry={() => posQuery.refetch()}
        />
      )}

      {posQuery.data && (
        <section className="rounded-xl border border-slate-200 bg-white p-5 shadow-xs">
          {posQuery.data.content.length === 0 ? (
            <EmptyState
              title="No purchase orders found"
              description="Adjust filters or create a purchase order from an approved purchase request."
            />
          ) : (
            <>
              <div className="overflow-x-auto">
                <table className="min-w-full divide-y divide-slate-200 text-left text-sm">
                  <thead>
                    <tr className="text-xs font-medium tracking-wide text-slate-500 uppercase">
                      <th className="py-2.5 pr-4">PO #</th>
                      <th className="py-2.5 pr-4">Request #</th>
                      <th className="py-2.5 pr-4">Vendor</th>
                      <th className="py-2.5 pr-4">Order Date</th>
                      <th className="py-2.5 pr-4">Status</th>
                      <th className="py-2.5 text-right">Total</th>
                    </tr>
                  </thead>
                  <tbody className="divide-y divide-slate-100">
                    {posQuery.data.content.map((po) => (
                      <tr key={po.id} className="hover:bg-slate-50">
                        <td className="py-3 pr-4 font-mono text-xs font-medium text-indigo-700">
                          <Link to={`${basePath}/purchase-orders/${po.id}`} className="hover:underline">
                            {po.poNumber}
                          </Link>
                          {po.replacesPoNumber && (
                            <span className="mt-0.5 block font-sans text-[11px] font-normal text-slate-500">
                              Replaces {po.replacesPoNumber}
                            </span>
                          )}
                          {po.replacedByPoNumber && (
                            <span className="mt-0.5 block font-sans text-[11px] font-normal text-amber-700">
                              Replaced by {po.replacedByPoNumber}
                            </span>
                          )}
                        </td>
                        <td className="py-3 pr-4 font-mono text-xs text-slate-600">{po.requestNumber}</td>
                        <td className="py-3 pr-4 font-medium text-slate-900">{po.vendorName}</td>
                        <td className="py-3 pr-4 text-slate-600">{formatDate(po.orderDate)}</td>
                        <td className="py-3 pr-4">
                          <StatusBadge status={po.status} />
                        </td>
                        <td className="py-3 text-right font-medium text-slate-900">
                          {formatCurrencyInr(po.totalAmount)}
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>

              <div className="mt-4 flex flex-col items-center justify-between gap-3 border-t border-slate-100 pt-4 text-xs text-slate-600 sm:flex-row">
                <span>
                  Page {posQuery.data.page + 1} of {Math.max(1, posQuery.data.totalPages)} ({posQuery.data.totalElements}{' '}
                  total)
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
                    disabled={posQuery.data.last}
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
