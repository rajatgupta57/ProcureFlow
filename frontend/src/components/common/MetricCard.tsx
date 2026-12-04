import type { ReactNode } from 'react';

interface MetricCardProps {
  label: string;
  value: string | number;
  hint?: string;
  icon?: ReactNode;
}

export function MetricCard({ label, value, hint, icon }: MetricCardProps) {
  return (
    <div className="rounded-xl border border-[var(--border)] bg-[var(--surface)] p-5 shadow-xs">
      <div className="flex items-start justify-between gap-3">
        <div>
          <p className="text-xs font-medium tracking-wide text-[var(--muted-foreground)] uppercase">{label}</p>
          <p className="mt-2 text-2xl font-semibold tracking-tight text-[var(--foreground)]">{value}</p>
          {hint && <p className="mt-1 text-xs text-[var(--muted-foreground)]">{hint}</p>}
        </div>
        {icon && (
          <div className="flex h-9 w-9 shrink-0 items-center justify-center rounded-lg bg-[var(--surface-muted)] text-[var(--muted-foreground)]">
            {icon}
          </div>
        )}
      </div>
    </div>
  );
}
