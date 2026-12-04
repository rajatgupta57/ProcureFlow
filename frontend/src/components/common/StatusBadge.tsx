import { formatEnumLabel } from '../../lib/format';

const AMBER = 'bg-amber-50 text-amber-700 ring-amber-600/20 dark:bg-amber-500/15 dark:text-amber-300 dark:ring-amber-400/30';
const INDIGO = 'bg-indigo-50 text-indigo-700 ring-indigo-600/20 dark:bg-indigo-500/15 dark:text-indigo-300 dark:ring-indigo-400/30';
const EMERALD = 'bg-emerald-50 text-emerald-700 ring-emerald-600/20 dark:bg-emerald-500/15 dark:text-emerald-300 dark:ring-emerald-400/30';
const RED = 'bg-red-50 text-red-700 ring-red-600/20 dark:bg-red-500/15 dark:text-red-300 dark:ring-red-400/30';
const NEUTRAL = 'bg-slate-100 text-slate-700 ring-slate-600/20 dark:bg-slate-800 dark:text-slate-300 dark:ring-slate-600/40';
const MUTED = 'bg-slate-100 text-slate-600 ring-slate-500/20 dark:bg-slate-800 dark:text-slate-400 dark:ring-slate-600/40';

const STATUS_STYLES: Record<string, string> = {
  PENDING_APPROVAL: AMBER,
  UNDER_REVIEW: AMBER,
  PENDING: AMBER,
  PENDING_EXTRACTION: AMBER,
  PROCESSING: INDIGO,
  OPEN: AMBER,
  DISCREPANCY_FOUND: AMBER,
  CREATED: NEUTRAL,
  RECEIVED: NEUTRAL,
  EXTRACTED: INDIGO,
  SENT: INDIGO,
  PARTIALLY_BILLED: INDIGO,
  PARTIALLY_PAID: INDIGO,
  ACTIVE: EMERALD,
  APPROVED: EMERALD,
  VERIFIED: EMERALD,
  MATCHED: EMERALD,
  RESOLVED: EMERALD,
  COMPLETED: EMERALD,
  RECORDED: EMERALD,
  PAID: EMERALD,
  DISMISSED: MUTED,
  REJECTED: RED,
  FAILED: RED,
  EXTRACTION_FAILED: RED,
  REVERSED: RED,
  REVOKED: RED,
  EXPIRED: MUTED,
  CANCELLED: MUTED,
};

export function StatusBadge({ status }: { status: string }) {
  const tone = STATUS_STYLES[status] ?? NEUTRAL;
  return (
    <span className={`inline-flex items-center rounded-md px-2 py-0.5 text-xs font-medium ring-1 ring-inset ${tone}`}>
      {formatEnumLabel(status)}
    </span>
  );
}
