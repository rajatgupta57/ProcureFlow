import { zodResolver } from '@hookform/resolvers/zod';
import { AlertCircle, CheckCircle2, Loader2, Lock, Mail, RefreshCw } from 'lucide-react';
import { useCallback, useEffect, useRef, useState } from 'react';
import { useForm } from 'react-hook-form';
import { Navigate, useLocation, useNavigate } from 'react-router-dom';
import { z } from 'zod';
import { BrandLogo } from '../../components/common/BrandLogo';
import { ThemeToggle } from '../../components/common/ThemeToggle';
import { useAuth } from '../../hooks/useAuth';
import { ApiError } from '../../services/apiClient';
import { authService } from '../../services/authService';
import { ROLE_DASHBOARD_PATHS } from '../../types/auth';

const loginSchema = z.object({
  email: z.string().trim().min(1, 'Email is required').email('Enter a valid corporate email address'),
  password: z.string().min(1, 'Password is required'),
});

type LoginFormValues = z.infer<typeof loginSchema>;
type ServerStatus = 'connecting' | 'waking' | 'ready' | 'unavailable';

const WAKING_THRESHOLD_MS = 2500;

export function LoginPage() {
  const { isAuthenticated, user, login, sessionMessage, clearSessionMessage } = useAuth();
  const navigate = useNavigate();
  const location = useLocation();
  const [submitError, setSubmitError] = useState<string | null>(null);
  const [serverStatus, setServerStatus] = useState<ServerStatus>('connecting');
  const [isOffline, setIsOffline] = useState(false);
  const activeCheckRef = useRef<AbortController | null>(null);
  const wakingTimerRef = useRef<number | null>(null);

  const clearWakingTimer = useCallback(() => {
    if (wakingTimerRef.current !== null) {
      window.clearTimeout(wakingTimerRef.current);
      wakingTimerRef.current = null;
    }
  }, []);

  const runHealthCheck = useCallback(async () => {
    activeCheckRef.current?.abort();
    clearWakingTimer();

    if (typeof navigator !== 'undefined' && navigator.onLine === false) {
      setIsOffline(true);
      setServerStatus('unavailable');
      return;
    }

    const controller = new AbortController();
    activeCheckRef.current = controller;
    setIsOffline(false);
    setServerStatus('connecting');

    wakingTimerRef.current = window.setTimeout(() => {
      if (!controller.signal.aborted) {
        setServerStatus('waking');
      }
    }, WAKING_THRESHOLD_MS);

    try {
      await authService.checkHealth(controller.signal);
      if (!controller.signal.aborted) {
        clearWakingTimer();
        setServerStatus('ready');
      }
    } catch {
      if (!controller.signal.aborted) {
        clearWakingTimer();
        setIsOffline(typeof navigator !== 'undefined' && navigator.onLine === false);
        setServerStatus('unavailable');
      }
    } finally {
      if (activeCheckRef.current === controller) {
        activeCheckRef.current = null;
      }
    }
  }, [clearWakingTimer]);

  useEffect(() => {
    if (isAuthenticated && user) return;
    void runHealthCheck();
    return () => {
      activeCheckRef.current?.abort();
      clearWakingTimer();
    };
  }, [isAuthenticated, user, runHealthCheck, clearWakingTimer]);

  const fromLocation = (location.state as { from?: { pathname?: string; search?: string } } | null)?.from;
  const fromPath =
    fromLocation?.pathname &&
    fromLocation.pathname.startsWith('/') &&
    fromLocation.pathname !== '/login' &&
    fromLocation.pathname !== '/unauthorized'
      ? `${fromLocation.pathname}${fromLocation.search ?? ''}`
      : null;

  const {
    register,
    handleSubmit,
    formState: { errors, isSubmitting },
  } = useForm<LoginFormValues>({
    resolver: zodResolver(loginSchema),
    defaultValues: { email: '', password: '' },
  });

  if (isAuthenticated && user) {
    return <Navigate to={ROLE_DASHBOARD_PATHS[user.role]} replace />;
  }

  const onSubmit = async (values: LoginFormValues) => {
    setSubmitError(null);
    clearSessionMessage();
    try {
      const authenticatedUser = await login(values);
      navigate(fromPath ?? ROLE_DASHBOARD_PATHS[authenticatedUser.role], { replace: true });
    } catch (err) {
      if (err instanceof ApiError) {
        setSubmitError(err.message);
      } else if (err instanceof Error) {
        setSubmitError(err.message);
      } else {
        setSubmitError('Unable to sign in. Please try again.');
      }
    }
  };

  const bannerMessage = submitError ?? sessionMessage;

  return (
    <div className="relative flex min-h-screen flex-col justify-center bg-[var(--background)] px-4 py-12 text-[var(--foreground)] sm:px-6 lg:px-8">
      <div className="absolute top-4 right-4 sm:top-6 sm:right-6">
        <ThemeToggle />
      </div>
      <div className="mx-auto w-full max-w-md">
        <div className="mb-8 text-center">
          <div className="mb-3 flex justify-center">
            <BrandLogo className="h-10" />
          </div>
          <h1 className="sr-only">ProcureFlow</h1>
          <p className="mt-1 text-sm text-[var(--muted-foreground)]">Sign in to your procurement workspace</p>
        </div>

        <div className="rounded-xl border border-[var(--border)] bg-[var(--surface)] p-6 shadow-sm sm:p-8">
          <div
            role="status"
            aria-live="polite"
            className={`mb-5 flex items-center justify-between gap-2 rounded-lg border px-3 py-2 text-xs ${
              serverStatus === 'ready'
                ? 'border-emerald-200 bg-emerald-50 text-emerald-700'
                : serverStatus === 'unavailable'
                  ? 'border-amber-200 bg-amber-50 text-amber-800'
                  : 'border-slate-200 bg-slate-50 text-slate-600'
            }`}
          >
            <div className="flex items-center gap-2">
              {serverStatus === 'ready' ? (
                <CheckCircle2 className="h-3.5 w-3.5 shrink-0" aria-hidden="true" />
              ) : serverStatus === 'unavailable' ? (
                <AlertCircle className="h-3.5 w-3.5 shrink-0" aria-hidden="true" />
              ) : (
                <Loader2 className="h-3.5 w-3.5 shrink-0 animate-spin" aria-hidden="true" />
              )}
              <span>
                {serverStatus === 'connecting' && 'Connecting to server...'}
                {serverStatus === 'waking' && 'Server is waking up. This may take a minute...'}
                {serverStatus === 'ready' && 'Server is ready.'}
                {serverStatus === 'unavailable' &&
                  (isOffline ? 'You appear to be offline. Please retry.' : 'Server unavailable. Please retry.')}
              </span>
            </div>
            {serverStatus === 'unavailable' && (
              <button
                type="button"
                onClick={() => void runHealthCheck()}
                className="inline-flex shrink-0 items-center gap-1 rounded border border-amber-300 bg-white px-2 py-0.5 text-xs font-medium text-amber-900 hover:bg-amber-100"
              >
                <RefreshCw className="h-3 w-3" aria-hidden="true" />
                Retry
              </button>
            )}
          </div>

          {bannerMessage && (
            <div
              role="alert"
              className="mb-5 flex items-start gap-2.5 rounded-lg border border-red-200 bg-red-50 p-3 text-sm text-red-700"
            >
              <AlertCircle className="mt-0.5 h-4 w-4 shrink-0" aria-hidden="true" />
              <span>{bannerMessage}</span>
            </div>
          )}

          <form onSubmit={handleSubmit(onSubmit)} noValidate className="space-y-5">
            <div>
              <label htmlFor="email" className="block text-sm font-medium text-slate-700">
                Corporate Email
              </label>
              <div className="relative mt-1.5">
                <Mail
                  className="pointer-events-none absolute top-1/2 left-3 h-4 w-4 -translate-y-1/2 text-slate-400"
                  aria-hidden="true"
                />
                <input
                  id="email"
                  type="email"
                  autoComplete="email"
                  placeholder="name@company.com"
                  {...register('email')}
                  className="block w-full rounded-lg border border-slate-300 bg-white py-2 pr-3 pl-9 text-sm text-slate-900 placeholder:text-slate-400 focus:border-indigo-600 focus:ring-2 focus:ring-indigo-600/20 focus:outline-none"
                />
              </div>
              {errors.email && (
                <p className="mt-1.5 text-xs text-red-600">{errors.email.message}</p>
              )}
            </div>

            <div>
              <label htmlFor="password" className="block text-sm font-medium text-slate-700">
                Password
              </label>
              <div className="relative mt-1.5">
                <Lock
                  className="pointer-events-none absolute top-1/2 left-3 h-4 w-4 -translate-y-1/2 text-slate-400"
                  aria-hidden="true"
                />
                <input
                  id="password"
                  type="password"
                  autoComplete="current-password"
                  placeholder="Enter your password"
                  {...register('password')}
                  className="block w-full rounded-lg border border-slate-300 bg-white py-2 pr-3 pl-9 text-sm text-slate-900 placeholder:text-slate-400 focus:border-indigo-600 focus:ring-2 focus:ring-indigo-600/20 focus:outline-none"
                />
              </div>
              {errors.password && (
                <p className="mt-1.5 text-xs text-red-600">{errors.password.message}</p>
              )}
            </div>

            <button
              type="submit"
              disabled={isSubmitting}
              className="flex w-full items-center justify-center rounded-lg bg-indigo-600 px-4 py-2.5 text-sm font-medium text-white transition hover:bg-indigo-700 focus:ring-2 focus:ring-indigo-600/40 focus:outline-none disabled:cursor-not-allowed disabled:opacity-60"
            >
              {isSubmitting ? 'Signing in...' : 'Sign in'}
            </button>
          </form>
        </div>
      </div>
    </div>
  );
}
