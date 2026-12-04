import { AlertTriangle, Inbox } from 'lucide-react';

export function DashboardLoadingState({ label = 'Loading dashboard...' }: { label?: string }) {
  return (
    <div className="space-y-6" role="status" aria-live="polite">
      <div className="grid grid-cols-1 gap-4 sm:grid-cols-2 lg:grid-cols-4">
        {[0, 1, 2, 3].map((idx) => (
          <div key={idx} className="h-28 animate-pulse rounded-xl border border-[var(--border)] bg-[var(--surface)] p-5">
            <div className="h-3 w-24 rounded bg-[var(--surface-muted)]" />
            <div className="mt-4 h-7 w-20 rounded bg-[var(--surface-muted)]" />
          </div>
        ))}
      </div>
      <div className="flex items-center justify-center rounded-xl border border-[var(--border)] bg-[var(--surface)] py-12 text-sm text-[var(--muted-foreground)]">
        {label}
      </div>
    </div>
  );
}

export function DashboardErrorState({
  title = 'Unable to load dashboard',
  message,
  onRetry,
}: {
  title?: string;
  message: string;
  onRetry?: () => void;
}) {
  return (
    <div
      role="alert"
      className="rounded-xl border border-red-200 bg-red-50 p-6 text-red-800"
    >
      <div className="flex items-start gap-3">
        <AlertTriangle className="mt-0.5 h-5 w-5 shrink-0 text-red-600" aria-hidden="true" />
        <div className="flex-1">
          <h2 className="text-sm font-semibold">{title}</h2>
          <p className="mt-1 text-sm text-red-700">{message}</p>
          {onRetry && (
            <button
              type="button"
              onClick={onRetry}
              className="mt-4 rounded-lg border border-red-300 bg-white px-3 py-1.5 text-xs font-medium text-red-700 hover:bg-red-100"
            >
              Retry
            </button>
          )}
        </div>
      </div>
    </div>
  );
}

export function EmptyState({ title, description }: { title: string; description: string }) {
  return (
    <div className="flex flex-col items-center justify-center rounded-lg border border-dashed border-[var(--border)] px-4 py-8 text-center">
      <Inbox className="h-7 w-7 text-[var(--muted-foreground)]" aria-hidden="true" />
      <p className="mt-2 text-sm font-medium text-[var(--foreground)]">{title}</p>
      <p className="mt-1 text-xs text-[var(--muted-foreground)]">{description}</p>
    </div>
  );
}
