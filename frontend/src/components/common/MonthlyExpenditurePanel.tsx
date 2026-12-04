import { formatCurrencyInr } from '../../lib/format';
import type { MonthlyExpenditurePoint } from '../../types/dashboard';
import { EmptyState } from './StatePanels';

interface MonthlyExpenditurePanelProps {
  data: MonthlyExpenditurePoint[] | undefined;
}

export function MonthlyExpenditurePanel({ data }: MonthlyExpenditurePanelProps) {
  if (!data) {
    return null;
  }

  const maxAmount = data.reduce(
    (max, point) => Math.max(max, point.verifiedInvoicedAmount, point.paidAmount),
    0,
  );

  return (
    <section className="rounded-xl border border-slate-200 bg-white p-5 shadow-xs">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <div>
          <h2 className="text-sm font-semibold text-slate-900">Monthly Expenditure (INR)</h2>
          <p className="mt-0.5 text-xs text-slate-500">
            Compares verified invoice totals against actually recorded payments.
          </p>
        </div>
        <div className="flex items-center gap-4 text-xs text-slate-600">
          <span className="inline-flex items-center gap-1.5">
            <span className="h-2.5 w-2.5 rounded-xs bg-indigo-500" aria-hidden="true" />
            Verified Invoiced
          </span>
          <span className="inline-flex items-center gap-1.5">
            <span className="h-2.5 w-2.5 rounded-xs bg-emerald-500" aria-hidden="true" />
            Actually Paid
          </span>
        </div>
      </div>

      {data.length === 0 ? (
        <div className="mt-4">
          <EmptyState
            title="No monthly expenditure data"
            description="No verified invoices or recorded payments fall inside this range."
          />
        </div>
      ) : (
        <div className="mt-4 space-y-3">
          {data.map((point) => {
            const invoicedPct = maxAmount > 0 ? Math.round((point.verifiedInvoicedAmount / maxAmount) * 100) : 0;
            const paidPct = maxAmount > 0 ? Math.round((point.paidAmount / maxAmount) * 100) : 0;
            return (
              <div key={point.month} className="space-y-1">
                <div className="flex flex-wrap items-center justify-between gap-2 text-xs">
                  <span className="font-mono font-medium text-slate-700">{point.month}</span>
                  <div className="flex flex-wrap items-center gap-4">
                    <span className="text-slate-600">
                      Invoiced:{' '}
                      <strong className="font-semibold text-slate-900">
                        {formatCurrencyInr(point.verifiedInvoicedAmount)}
                      </strong>
                    </span>
                    <span className="text-slate-600">
                      Paid:{' '}
                      <strong className="font-semibold text-emerald-700">
                        {formatCurrencyInr(point.paidAmount)}
                      </strong>
                    </span>
                  </div>
                </div>
                <div className="space-y-1">
                  <div className="h-2 w-full overflow-hidden rounded-full bg-slate-100">
                    <div
                      className="h-full rounded-full bg-indigo-500 transition-all"
                      style={{ width: `${invoicedPct}%` }}
                    />
                  </div>
                  <div className="h-2 w-full overflow-hidden rounded-full bg-slate-100">
                    <div
                      className="h-full rounded-full bg-emerald-500 transition-all"
                      style={{ width: `${paidPct}%` }}
                    />
                  </div>
                </div>
              </div>
            );
          })}
        </div>
      )}
    </section>
  );
}
