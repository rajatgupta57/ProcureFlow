import { Calendar, RotateCcw } from 'lucide-react';
import { useEffect, useState } from 'react';
import type { DashboardFilterParams } from '../../types/dashboard';

interface DateRangeFilterBarProps {
  filters: DashboardFilterParams;
  onApply: (next: DashboardFilterParams) => void;
}

export function DateRangeFilterBar({ filters, onApply }: DateRangeFilterBarProps) {
  const [fromDate, setFromDate] = useState(filters.fromDate ?? '');
  const [toDate, setToDate] = useState(filters.toDate ?? '');
  const [validationError, setValidationError] = useState<string | null>(null);

  useEffect(() => {
    setFromDate(filters.fromDate ?? '');
    setToDate(filters.toDate ?? '');
  }, [filters.fromDate, filters.toDate]);

  const handleApply = (e: React.FormEvent) => {
    e.preventDefault();
    if (fromDate && toDate && fromDate > toDate) {
      setValidationError('From date cannot be after To date.');
      return;
    }
    setValidationError(null);
    onApply({
      ...filters,
      fromDate: fromDate || undefined,
      toDate: toDate || undefined,
    });
  };

  const handleReset = () => {
    setFromDate('');
    setToDate('');
    setValidationError(null);
    onApply({ recentLimit: filters.recentLimit });
  };

  return (
    <form
      onSubmit={handleApply}
      className="flex flex-wrap items-end gap-3 rounded-xl border border-slate-200 bg-white p-4 shadow-xs"
    >
      <div>
        <label htmlFor="filter-from" className="block text-xs font-medium text-slate-600">
          From Date
        </label>
        <div className="relative mt-1">
          <Calendar className="pointer-events-none absolute top-1/2 left-2.5 h-3.5 w-3.5 -translate-y-1/2 text-slate-400" />
          <input
            id="filter-from"
            type="date"
            value={fromDate}
            onChange={(e) => setFromDate(e.target.value)}
            className="rounded-lg border border-slate-300 bg-white py-1.5 pr-2.5 pl-8 text-xs text-slate-800 focus:border-indigo-600 focus:outline-none"
          />
        </div>
      </div>

      <div>
        <label htmlFor="filter-to" className="block text-xs font-medium text-slate-600">
          To Date
        </label>
        <div className="relative mt-1">
          <Calendar className="pointer-events-none absolute top-1/2 left-2.5 h-3.5 w-3.5 -translate-y-1/2 text-slate-400" />
          <input
            id="filter-to"
            type="date"
            value={toDate}
            onChange={(e) => setToDate(e.target.value)}
            className="rounded-lg border border-slate-300 bg-white py-1.5 pr-2.5 pl-8 text-xs text-slate-800 focus:border-indigo-600 focus:outline-none"
          />
        </div>
      </div>

      <div className="flex items-center gap-2">
        <button
          type="submit"
          className="rounded-lg bg-indigo-600 px-3 py-1.5 text-xs font-medium text-white hover:bg-indigo-700"
        >
          Apply
        </button>
        {(filters.fromDate || filters.toDate || fromDate || toDate) && (
          <button
            type="button"
            onClick={handleReset}
            className="inline-flex items-center gap-1 rounded-lg border border-slate-300 bg-white px-3 py-1.5 text-xs font-medium text-slate-700 hover:bg-slate-50"
          >
            <RotateCcw className="h-3 w-3" />
            Reset
          </button>
        )}
      </div>

      {validationError && <p className="w-full text-xs text-red-600">{validationError}</p>}
    </form>
  );
}
