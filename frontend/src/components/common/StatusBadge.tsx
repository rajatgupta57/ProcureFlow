import { formatEnumLabel } from '../../lib/format';

const STATUS_STYLES: Record<string, string> = {
  PENDING_APPROVAL: 'bg-amber-50 text-amber-700 ring-amber-600/20',
  UNDER_REVIEW: 'bg-amber-50 text-amber-700 ring-amber-600/20',
  PENDING: 'bg-amber-50 text-amber-700 ring-amber-600/20',
  PENDING_EXTRACTION: 'bg-amber-50 text-amber-700 ring-amber-600/20',
  PROCESSING: 'bg-indigo-50 text-indigo-700 ring-indigo-600/20',
  OPEN: 'bg-amber-50 text-amber-700 ring-amber-600/20',
  DISCREPANCY_FOUND: 'bg-amber-50 text-amber-700 ring-amber-600/20',
  CREATED: 'bg-slate-100 text-slate-700 ring-slate-600/20',
  RECEIVED: 'bg-slate-100 text-slate-700 ring-slate-600/20',
  EXTRACTED: 'bg-indigo-50 text-indigo-700 ring-indigo-600/20',
  SENT: 'bg-indigo-50 text-indigo-700 ring-indigo-600/20',
  PARTIALLY_BILLED: 'bg-indigo-50 text-indigo-700 ring-indigo-600/20',
  PARTIALLY_PAID: 'bg-indigo-50 text-indigo-700 ring-indigo-600/20',
  ACTIVE: 'bg-emerald-50 text-emerald-700 ring-emerald-600/20',
  APPROVED: 'bg-emerald-50 text-emerald-700 ring-emerald-600/20',
  VERIFIED: 'bg-emerald-50 text-emerald-700 ring-emerald-600/20',
  MATCHED: 'bg-emerald-50 text-emerald-700 ring-emerald-600/20',
  RESOLVED: 'bg-emerald-50 text-emerald-700 ring-emerald-600/20',
  COMPLETED: 'bg-emerald-50 text-emerald-700 ring-emerald-600/20',
  RECORDED: 'bg-emerald-50 text-emerald-700 ring-emerald-600/20',
  PAID: 'bg-emerald-50 text-emerald-700 ring-emerald-600/20',
  DISMISSED: 'bg-slate-100 text-slate-600 ring-slate-500/20',
  REJECTED: 'bg-red-50 text-red-700 ring-red-600/20',
  FAILED: 'bg-red-50 text-red-700 ring-red-600/20',
  EXTRACTION_FAILED: 'bg-red-50 text-red-700 ring-red-600/20',
  REVERSED: 'bg-red-50 text-red-700 ring-red-600/20',
  REVOKED: 'bg-red-50 text-red-700 ring-red-600/20',
  EXPIRED: 'bg-slate-100 text-slate-600 ring-slate-500/20',
  CANCELLED: 'bg-slate-100 text-slate-600 ring-slate-500/20',
};

export function StatusBadge({ status }: { status: string }) {
  const tone = STATUS_STYLES[status] ?? 'bg-slate-100 text-slate-700 ring-slate-600/20';
  return (
    <span className={`inline-flex items-center rounded-md px-2 py-0.5 text-xs font-medium ring-1 ring-inset ${tone}`}>
      {formatEnumLabel(status)}
    </span>
  );
}
