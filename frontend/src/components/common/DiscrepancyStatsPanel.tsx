import { AlertTriangle } from 'lucide-react';
import { Link } from 'react-router-dom';
import { formatDateTime, formatEnumLabel } from '../../lib/format';
import type { DiscrepancySummary } from '../../types/dashboard';
import { EmptyState } from './StatePanels';

interface DiscrepancyStatsPanelProps {
  discrepancies: DiscrepancySummary | null | undefined;
  linkInvoices?: boolean;
}

export function DiscrepancyStatsPanel({
  discrepancies,
  linkInvoices = false,
}: DiscrepancyStatsPanelProps) {
  if (!discrepancies) {
    return null;
  }

  const types = Object.entries(discrepancies.openByType);

  return (
    <section className="rounded-xl border border-slate-200 bg-white p-5 shadow-xs">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <div className="flex items-center gap-2">
          <AlertTriangle className="h-4 w-4 text-amber-600" aria-hidden="true" />
          <h2 className="text-sm font-semibold text-slate-900">Invoice Discrepancy Intelligence</h2>
        </div>
        <div className="flex flex-wrap items-center gap-3 text-xs">
          <span className="rounded-full bg-amber-50 px-2.5 py-0.5 font-medium text-amber-800">
            Open: {discrepancies.openCount}
          </span>
          <span className="rounded-full bg-red-50 px-2.5 py-0.5 font-medium text-red-700">
            Aging (&gt;7d): {discrepancies.agingOpenCount}
          </span>
          <span className="rounded-full bg-emerald-50 px-2.5 py-0.5 font-medium text-emerald-700">
            Resolved in Period: {discrepancies.resolvedInPeriodCount}
          </span>
        </div>
      </div>

      {types.length > 0 && (
        <div className="mt-4 flex flex-wrap gap-2">
          {types.map(([type, count]) => (
            <span
              key={type}
              className="rounded-lg border border-slate-200 bg-slate-50 px-2.5 py-1 text-xs text-slate-700"
            >
              <span className="font-medium text-slate-900">{formatEnumLabel(type)}</span>: {count}
            </span>
          ))}
        </div>
      )}

      {discrepancies.recentOpen.length === 0 ? (
        <div className="mt-4">
          <EmptyState
            title="No open discrepancies"
            description="All extracted invoices are currently matched or resolved."
          />
        </div>
      ) : (
        <div className="mt-4 overflow-x-auto">
          <table className="min-w-full divide-y divide-slate-200 text-left text-xs">
            <thead>
              <tr className="font-medium tracking-wide text-slate-500 uppercase">
                <th className="py-2 pr-4">Invoice</th>
                <th className="py-2 pr-4">Vendor</th>
                <th className="py-2 pr-4">Type</th>
                <th className="py-2 pr-4">Details</th>
                <th className="py-2 text-right">Detected</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-100">
              {discrepancies.recentOpen.map((alert) => (
                <tr key={alert.discrepancyId}>
                  <td className="py-2.5 pr-4 font-mono font-medium text-slate-900">
                    {linkInvoices ? (
                      <Link
                        to={`/finance/invoices/${alert.invoiceId}`}
                        className="text-indigo-700 hover:underline"
                      >
                        {alert.invoiceNumber}
                      </Link>
                    ) : (
                      alert.invoiceNumber
                    )}
                  </td>
                  <td className="py-2.5 pr-4 text-slate-700">{alert.vendorName}</td>
                  <td className="py-2.5 pr-4">
                    <span className="rounded bg-amber-50 px-2 py-0.5 font-medium text-amber-800">
                      {formatEnumLabel(alert.discrepancyType)}
                    </span>
                  </td>
                  <td className="py-2.5 pr-4 text-slate-600">{alert.description}</td>
                  <td className="py-2.5 text-right whitespace-nowrap text-slate-500">
                    {formatDateTime(alert.createdAt)}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </section>
  );
}
