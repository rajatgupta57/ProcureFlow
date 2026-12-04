import { zodResolver } from '@hookform/resolvers/zod';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { AlertCircle, CheckCircle2, Settings } from 'lucide-react';
import { useEffect, useState } from 'react';
import { useForm } from 'react-hook-form';
import { z } from 'zod';
import { DashboardErrorState, DashboardLoadingState, EmptyState } from '../../components/common/StatePanels';
import { formatDateTime } from '../../lib/format';
import { adminService } from '../../services/adminService';
import { ApiError } from '../../services/apiClient';

const ROUNDING_TOLERANCE_KEY = 'INVOICE_ROUNDING_TOLERANCE_INR';

const toleranceSchema = z.object({
  value: z
    .string()
    .trim()
    .min(1, 'Rounding tolerance is required')
    .refine((val) => /^\d+(\.\d{1,2})?$/.test(val), {
      message: 'Enter a non-negative INR amount with at most 2 decimal places',
    })
    .refine((val) => {
      const parsed = Number(val);
      return Number.isFinite(parsed) && parsed >= 0 && parsed <= 10;
    }, {
      message: 'Rounding tolerance must be between 0.00 and 10.00 INR',
    }),
});

type ToleranceFormValues = z.infer<typeof toleranceSchema>;

export function SystemSettingsPage() {
  const queryClient = useQueryClient();
  const [successMessage, setSuccessMessage] = useState<string | null>(null);

  const settingsQuery = useQuery({
    queryKey: ['admin', 'settings'],
    queryFn: () => adminService.listSettings(),
  });

  const toleranceSetting = settingsQuery.data?.find((s) => s.key === ROUNDING_TOLERANCE_KEY) ?? null;

  const {
    register,
    handleSubmit,
    reset,
    formState: { errors },
  } = useForm<ToleranceFormValues>({
    resolver: zodResolver(toleranceSchema),
    defaultValues: {
      value: '',
    },
  });

  useEffect(() => {
    if (toleranceSetting?.value != null) {
      reset({ value: toleranceSetting.value });
    }
  }, [toleranceSetting?.value, reset]);

  const mutation = useMutation({
    mutationFn: (values: ToleranceFormValues) =>
      adminService.updateSetting(ROUNDING_TOLERANCE_KEY, { value: values.value.trim() }),
    onMutate: () => {
      setSuccessMessage(null);
    },
    onSuccess: async (updated) => {
      setSuccessMessage(
        `Updated ${updated.key} to ₹${updated.value ?? updated.numericValue?.toFixed(2) ?? ''}.`,
      );
      queryClient.setQueryData(
        ['admin', 'settings'],
        (prev: typeof settingsQuery.data) =>
          prev ? prev.map((item) => (item.key === updated.key ? updated : item)) : [updated],
      );
      await queryClient.invalidateQueries({ queryKey: ['admin', 'settings'] });
    },
  });

  return (
    <div className="space-y-6">
      <div>
        <h1 className="text-xl font-semibold text-slate-900">System Settings</h1>
        <p className="mt-1 text-sm text-slate-600">
          Configure platform-wide financial matching rules and operational thresholds.
        </p>
      </div>

      {settingsQuery.isLoading && <DashboardLoadingState label="Loading system settings..." />}

      {settingsQuery.isError && (
        <DashboardErrorState
          title="Unable to load system settings"
          message={
            settingsQuery.error instanceof ApiError
              ? settingsQuery.error.message
              : 'Failed to load system settings.'
          }
          onRetry={() => settingsQuery.refetch()}
        />
      )}

      {settingsQuery.data && !toleranceSetting && (
        <EmptyState
          title="No configurable settings found"
          description="Expected system setting INVOICE_ROUNDING_TOLERANCE_INR was not returned by the server."
        />
      )}

      {toleranceSetting && (
        <section className="rounded-xl border border-slate-200 bg-white p-6 shadow-xs">
          <div className="flex items-start gap-3 border-b border-slate-100 pb-4">
            <div className="flex h-9 w-9 shrink-0 items-center justify-center rounded-lg bg-indigo-50 text-indigo-600">
              <Settings className="h-4 w-4" aria-hidden="true" />
            </div>
            <div className="min-w-0 flex-1">
              <div className="flex flex-wrap items-center justify-between gap-2">
                <h2 className="text-sm font-semibold text-slate-900">{toleranceSetting.key}</h2>
                <span className="rounded-full bg-slate-100 px-2.5 py-0.5 text-xs font-medium text-slate-700">
                  Current: ₹{toleranceSetting.value ?? '—'}
                </span>
              </div>
              <p className="mt-1 text-sm text-slate-600">{toleranceSetting.description}</p>
              <p className="mt-1 text-xs text-slate-500">
                Allowed range: ₹0.00 to ₹10.00 INR · Last updated {formatDateTime(toleranceSetting.updatedAt)}
              </p>
            </div>
          </div>

          {successMessage && (
            <div
              role="status"
              className="mt-4 flex items-center gap-2 rounded-lg border border-emerald-200 bg-emerald-50 p-3 text-sm text-emerald-800"
            >
              <CheckCircle2 className="h-4 w-4 shrink-0 text-emerald-600" aria-hidden="true" />
              <span>{successMessage}</span>
            </div>
          )}

          {mutation.isError && (
            <div
              role="alert"
              className="mt-4 flex items-center gap-2 rounded-lg border border-red-200 bg-red-50 p-3 text-sm text-red-700"
            >
              <AlertCircle className="h-4 w-4 shrink-0" aria-hidden="true" />
              <span>
                {mutation.error instanceof ApiError
                  ? mutation.error.message
                  : 'Failed to update system setting.'}
              </span>
            </div>
          )}

          <form
            onSubmit={handleSubmit((values) => mutation.mutate(values))}
            className="mt-5 flex flex-col gap-4 sm:flex-row sm:items-end"
            noValidate
          >
            <div className="w-full max-w-xs">
              <label
                htmlFor="rounding-tolerance-input"
                className="block text-xs font-medium text-slate-700"
              >
                INR Rounding Tolerance (₹0.00 – ₹10.00)
              </label>
              <input
                id="rounding-tolerance-input"
                type="text"
                inputMode="decimal"
                step="0.01"
                {...register('value')}
                className="mt-1 w-full rounded-lg border border-slate-300 px-3 py-2 text-sm text-slate-900 focus:border-indigo-600 focus:outline-none"
                placeholder="0.50"
              />
              {errors.value && (
                <p role="alert" className="mt-1 text-xs text-red-600">
                  {errors.value.message}
                </p>
              )}
            </div>

            <button
              type="submit"
              disabled={mutation.isPending}
              className="inline-flex items-center justify-center rounded-lg bg-indigo-600 px-4 py-2 text-sm font-medium text-white hover:bg-indigo-700 disabled:cursor-not-allowed disabled:opacity-60"
            >
              {mutation.isPending ? 'Saving...' : 'Save Setting'}
            </button>
          </form>
        </section>
      )}
    </div>
  );
}
