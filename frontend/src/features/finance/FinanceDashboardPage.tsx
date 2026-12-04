import { useQuery } from '@tanstack/react-query';
import { CreditCard, FileCheck2, IndianRupee, ShoppingCart } from 'lucide-react';
import { useState } from 'react';
import { Link } from 'react-router-dom';
import { DateRangeFilterBar } from '../../components/common/DateRangeFilterBar';
import { DiscrepancyStatsPanel } from '../../components/common/DiscrepancyStatsPanel';
import { MetricCard } from '../../components/common/MetricCard';
import { MonthlyExpenditurePanel } from '../../components/common/MonthlyExpenditurePanel';
import { DashboardErrorState, DashboardLoadingState, EmptyState } from '../../components/common/StatePanels';
import { StatusBadge } from '../../components/common/StatusBadge';
import { formatCurrencyInr, formatDate } from '../../lib/format';
import { ApiError } from '../../services/apiClient';
import { dashboardService } from '../../services/dashboardService';
import type { DashboardFilterParams } from '../../types/dashboard';

export function FinanceDashboardPage() {
  const [filters, setFilters] = useState<DashboardFilterParams>({ recentLimit: 5 });

  const query = useQuery({
    queryKey: ['dashboard', 'finance', filters],
    queryFn: () => dashboardService.getFinanceDashboard(filters),
  });

  return (
    <div className="space-y-6">
      <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
        <div>
          <h1 className="text-xl font-semibold text-slate-900">Finance Dashboard</h1>
          <p className="mt-1 text-sm text-slate-600">
            Monitor purchase orders, invoice verification, vendor spend, and pending payments.
          </p>
        </div>
        <div className="flex flex-wrap items-center gap-2">
          <Link
            to="/finance/purchase-orders"
            className="rounded-lg border border-slate-300 bg-white px-3 py-1.5 text-xs font-medium text-slate-700 hover:bg-slate-50"
          >
            Purchase Orders
          </Link>
          <Link
            to="/finance/invoices"
            className="rounded-lg border border-slate-300 bg-white px-3 py-1.5 text-xs font-medium text-slate-700 hover:bg-slate-50"
          >
            Invoices
          </Link>
          <Link
            to="/finance/payments"
            className="rounded-lg bg-indigo-600 px-3 py-1.5 text-xs font-medium text-white hover:bg-indigo-700"
          >
            Payments
          </Link>
        </div>
      </div>

      <DateRangeFilterBar filters={filters} onApply={setFilters} />

      {query.isLoading && <DashboardLoadingState label="Loading finance dashboard..." />}

      {query.isError && (
        <DashboardErrorState
          message={query.error instanceof ApiError ? query.error.message : 'Failed to load dashboard data.'}
          onRetry={() => query.refetch()}
        />
      )}

      {query.data && (
        <>
          <div className="grid grid-cols-1 gap-4 sm:grid-cols-2 lg:grid-cols-4">
            <MetricCard
              label="Total Ordered (Active POs)"
              value={formatCurrencyInr(query.data.purchaseOrders.totalOrderedAmount)}
              hint={`${query.data.purchaseOrders.totalCount} total POs`}
              icon={<ShoppingCart className="h-4 w-4" />}
            />
            <MetricCard
              label="Invoices"
              value={query.data.invoices.totalCount}
              hint={`Verified: ${query.data.invoices.countsByStatus.VERIFIED ?? 0} · Under Review: ${query.data.invoices.countsByStatus.UNDER_REVIEW ?? 0}`}
              icon={<FileCheck2 className="h-4 w-4" />}
            />
            <MetricCard
              label="Recorded Payments"
              value={formatCurrencyInr(query.data.payments.totalRecordedAmount)}
              hint={`${query.data.payments.recordedCount} recorded entries`}
              icon={<CreditCard className="h-4 w-4" />}
            />
            <MetricCard
              label="Outstanding Payable"
              value={formatCurrencyInr(query.data.payments.outstandingPayableAmount)}
              hint={`${query.data.payments.pendingInvoicesCount} verified invoices awaiting payment`}
              icon={<IndianRupee className="h-4 w-4" />}
            />
          </div>

          <div className="grid grid-cols-1 gap-6 lg:grid-cols-2">
            <section className="rounded-xl border border-slate-200 bg-white p-5 shadow-xs">
              <h2 className="text-sm font-semibold text-slate-900">Spend by Vendor</h2>
              <div className="mt-4">
                {query.data.spendByVendor.length === 0 ? (
                  <EmptyState
                    title="No vendor spend recorded"
                    description="Active purchase orders and recorded payments by vendor will appear here."
                  />
                ) : (
                  <div className="overflow-x-auto">
                    <table className="min-w-full divide-y divide-slate-200 text-left text-sm">
                      <thead>
                        <tr className="text-xs font-medium tracking-wide text-slate-500 uppercase">
                          <th className="py-2.5 pr-4">Vendor</th>
                          <th className="py-2.5 pr-4 text-right">POs</th>
                          <th className="py-2.5 pr-4 text-right">Ordered</th>
                          <th className="py-2.5 text-right">Paid</th>
                        </tr>
                      </thead>
                      <tbody className="divide-y divide-slate-100">
                        {query.data.spendByVendor.map((v) => (
                          <tr key={v.vendorId}>
                            <td className="py-3 pr-4 font-medium text-slate-900">{v.vendorName}</td>
                            <td className="py-3 pr-4 text-right text-slate-600">{v.purchaseOrderCount}</td>
                            <td className="py-3 pr-4 text-right text-slate-800">
                              {formatCurrencyInr(v.totalOrderedAmount)}
                            </td>
                            <td className="py-3 text-right font-medium text-slate-900">
                              {formatCurrencyInr(v.totalPaidAmount)}
                            </td>
                          </tr>
                        ))}
                      </tbody>
                    </table>
                  </div>
                )}
              </div>
            </section>

            <section className="rounded-xl border border-slate-200 bg-white p-5 shadow-xs">
              <h2 className="text-sm font-semibold text-slate-900">Verified Invoices Pending Payment</h2>
              <div className="mt-4">
                {query.data.recentPendingPayments.length === 0 ? (
                  <EmptyState
                    title="No pending payments"
                    description="Verified invoices with remaining balance will appear here."
                  />
                ) : (
                  <div className="overflow-x-auto">
                    <table className="min-w-full divide-y divide-slate-200 text-left text-sm">
                      <thead>
                        <tr className="text-xs font-medium tracking-wide text-slate-500 uppercase">
                          <th className="py-2.5 pr-4">Invoice #</th>
                          <th className="py-2.5 pr-4">Vendor</th>
                          <th className="py-2.5 pr-4">Payment</th>
                          <th className="py-2.5 pr-4">Due Date</th>
                          <th className="py-2.5 text-right">Amount</th>
                        </tr>
                      </thead>
                      <tbody className="divide-y divide-slate-100">
                        {query.data.recentPendingPayments.map((inv) => (
                          <tr key={inv.invoiceId} className="hover:bg-slate-50">
                            <td className="py-3 pr-4 font-mono text-xs font-medium text-indigo-700">
                              <Link to={`/finance/invoices/${inv.invoiceId}`} className="hover:underline">
                                {inv.invoiceNumber}
                              </Link>
                            </td>
                            <td className="py-3 pr-4 text-slate-700">{inv.vendorName}</td>
                            <td className="py-3 pr-4">
                              <StatusBadge status={inv.paymentStatus} />
                            </td>
                            <td className="py-3 pr-4 text-slate-500">{formatDate(inv.dueDate)}</td>
                            <td className="py-3 text-right font-medium text-slate-900">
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
          </div>

          <MonthlyExpenditurePanel data={query.data.monthlyExpenditure} />

          <DiscrepancyStatsPanel discrepancies={query.data.discrepancies} linkInvoices />
        </>
      )}
    </div>
  );
}
