import { ShieldAlert } from 'lucide-react';
import { Link } from 'react-router-dom';
import { BrandLogo } from '../../components/common/BrandLogo';
import { ThemeToggle } from '../../components/common/ThemeToggle';
import { useAuth } from '../../hooks/useAuth';
import { ROLE_DASHBOARD_PATHS } from '../../types/auth';

export function UnauthorizedPage() {
  const { user, logout } = useAuth();
  const homePath = user ? ROLE_DASHBOARD_PATHS[user.role] : '/login';

  return (
    <div className="relative flex min-h-screen items-center justify-center bg-[var(--background)] px-4 text-[var(--foreground)]">
      <div className="absolute top-4 right-4 sm:top-6 sm:right-6">
        <ThemeToggle />
      </div>
      <div className="w-full max-w-md rounded-xl border border-[var(--border)] bg-[var(--surface)] p-8 text-center shadow-sm">
        <div className="mb-5 flex justify-center">
          <BrandLogo className="h-7" />
        </div>
        <div className="mx-auto mb-4 flex h-12 w-12 items-center justify-center rounded-full bg-amber-50 text-amber-600 dark:bg-amber-500/15 dark:text-amber-300">
          <ShieldAlert className="h-6 w-6" aria-hidden="true" />
        </div>
        <h1 className="text-lg font-semibold text-[var(--foreground)]">Access Restricted</h1>
        <p className="mt-2 text-sm text-[var(--muted-foreground)]">
          Your current role does not have permission to view this page.
        </p>
        <div className="mt-6 flex items-center justify-center gap-3">
          <Link
            to={homePath}
            className="rounded-lg bg-indigo-600 px-4 py-2 text-sm font-medium text-white hover:bg-indigo-700"
          >
            Go to my dashboard
          </Link>
          <button
            type="button"
            onClick={() => logout()}
            className="rounded-lg border border-[var(--border)] bg-[var(--surface)] px-4 py-2 text-sm font-medium text-[var(--foreground)] hover:bg-[var(--surface-muted)]"
          >
            Sign out
          </button>
        </div>
      </div>
    </div>
  );
}
