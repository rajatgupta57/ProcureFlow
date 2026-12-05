import { zodResolver } from '@hookform/resolvers/zod';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { AlertCircle, ArrowLeft, CheckCircle2, UserCheck, UserX } from 'lucide-react';
import { useEffect, useState } from 'react';
import { useForm } from 'react-hook-form';
import { Link, useParams } from 'react-router-dom';
import { z } from 'zod';
import { DashboardErrorState, DashboardLoadingState } from '../../components/common/StatePanels';
import { formatDateTime } from '../../lib/format';
import { adminService } from '../../services/adminService';
import { ApiError } from '../../services/apiClient';
import { EMPLOYEE_ROLES, ROLE_LABELS, type EmployeeRole } from '../../types/auth';

const updateUserSchema = z.object({
  fullName: z.string().trim().min(1, 'Full name is required').max(100),
  email: z.string().trim().min(1, 'Email is required').email('Enter a valid email').max(150),
  managerId: z
    .string()
    .trim()
    .optional()
    .refine((val) => !val || z.string().uuid().safeParse(val).success, 'Manager ID must be a valid UUID'),
});

export function UserDetailsPage() {
  const { userId } = useParams<{ userId: string }>();
  const queryClient = useQueryClient();

  const [notice, setNotice] = useState<string | null>(null);
  const [selectedRole, setSelectedRole] = useState<EmployeeRole>('EMPLOYEE');
  const [confirmRole, setConfirmRole] = useState(false);
  const [confirmDeactivate, setConfirmDeactivate] = useState(false);
  const [confirmReactivate, setConfirmReactivate] = useState(false);

  const userQuery = useQuery({
    queryKey: ['admin', 'users', 'detail', userId],
    queryFn: () => adminService.getUser(userId!),
    enabled: Boolean(userId),
    retry: false,
  });

  const managersQuery = useQuery({
    queryKey: ['admin', 'active-managers'],
    queryFn: () => adminService.listActiveManagers(),
  });

  const form = useForm<z.infer<typeof updateUserSchema>>({
    resolver: zodResolver(updateUserSchema),
    defaultValues: { fullName: '', email: '', managerId: '' },
  });

  useEffect(() => {
    if (userQuery.data) {
      form.reset({
        fullName: userQuery.data.fullName,
        email: userQuery.data.email,
        managerId: userQuery.data.managerId ?? '',
      });
      setSelectedRole(userQuery.data.role);
    }
  }, [userQuery.data, form]);

  const updateMutation = useMutation({
    mutationFn: (values: z.infer<typeof updateUserSchema>) =>
      adminService.updateUser(userId!, {
        fullName: values.fullName.trim(),
        email: values.email.trim(),
        managerId: values.managerId?.trim() ? values.managerId.trim() : null,
      }),
    onSuccess: (updated) => {
      setNotice('User profile updated.');
      queryClient.setQueryData(['admin', 'users', 'detail', userId], updated);
      queryClient.invalidateQueries({ queryKey: ['admin', 'users'] });
      queryClient.invalidateQueries({ queryKey: ['admin', 'employees'] });
      queryClient.invalidateQueries({ queryKey: ['admin', 'active-managers'] });
    },
  });

  const clearOtherFeedback = (active: 'update' | 'role' | 'deactivate' | 'reactivate') => {
    setNotice(null);
    if (active !== 'update') updateMutation.reset();
    if (active !== 'role') roleMutation.reset();
    if (active !== 'deactivate') deactivateMutation.reset();
    if (active !== 'reactivate') reactivateMutation.reset();
  };

  const roleMutation = useMutation({
    mutationFn: (role: EmployeeRole) => adminService.updateUserRole(userId!, { role }),
    onMutate: () => clearOtherFeedback('role'),
    onSuccess: (updated) => {
      setConfirmRole(false);
      setSelectedRole(updated.role);
      setNotice(`Role updated to ${ROLE_LABELS[updated.role]}.`);
      queryClient.setQueryData(['admin', 'users', 'detail', userId], updated);
      queryClient.invalidateQueries({ queryKey: ['admin', 'users'] });
      queryClient.invalidateQueries({ queryKey: ['admin', 'employees'] });
      queryClient.invalidateQueries({ queryKey: ['admin', 'active-managers'] });
      queryClient.invalidateQueries({ queryKey: ['dashboard', 'admin'] });
    },
  });

  const deactivateMutation = useMutation({
    mutationFn: () => adminService.deactivateUser(userId!),
    onMutate: () => clearOtherFeedback('deactivate'),
    onSuccess: (updated) => {
      setConfirmDeactivate(false);
      setNotice(`Account ${updated.email} has been deactivated.`);
      queryClient.setQueryData(['admin', 'users', 'detail', userId], updated);
      queryClient.invalidateQueries({ queryKey: ['admin', 'users'] });
      queryClient.invalidateQueries({ queryKey: ['admin', 'employees'] });
      queryClient.invalidateQueries({ queryKey: ['admin', 'active-managers'] });
      queryClient.invalidateQueries({ queryKey: ['dashboard', 'admin'] });
    },
  });

  const reactivateMutation = useMutation({
    mutationFn: () => adminService.reactivateUser(userId!),
    onMutate: () => clearOtherFeedback('reactivate'),
    onSuccess: (updated) => {
      setConfirmReactivate(false);
      setNotice(`Account ${updated.email} has been reactivated.`);
      queryClient.setQueryData(['admin', 'users', 'detail', userId], updated);
      queryClient.invalidateQueries({ queryKey: ['admin', 'users'] });
      queryClient.invalidateQueries({ queryKey: ['admin', 'employees'] });
      queryClient.invalidateQueries({ queryKey: ['admin', 'active-managers'] });
      queryClient.invalidateQueries({ queryKey: ['dashboard', 'admin'] });
    },
  });

  const actionError =
    updateMutation.error ?? roleMutation.error ?? deactivateMutation.error ?? reactivateMutation.error;

  const availableManagers = (managersQuery.data ?? []).filter((m) => m.id !== userId);
  const currentManagerId = userQuery.data?.managerId ?? null;
  const currentManagerMissingFromActive =
    Boolean(currentManagerId) && !availableManagers.some((m) => m.id === currentManagerId);

  return (
    <div className="space-y-6">
      <Link
        to="/admin/users"
        className="inline-flex items-center gap-1 text-xs font-medium text-slate-600 hover:text-slate-900"
      >
        <ArrowLeft className="h-3.5 w-3.5" aria-hidden="true" />
        Back to users
      </Link>

      {notice && (
        <div
          role="status"
          className="flex items-center gap-2 rounded-xl border border-emerald-200 bg-emerald-50 p-4 text-sm text-emerald-800"
        >
          <CheckCircle2 className="h-4 w-4 shrink-0 text-emerald-600" aria-hidden="true" />
          <span>{notice}</span>
        </div>
      )}

      {actionError && (
        <div
          role="alert"
          className="flex items-center gap-2 rounded-xl border border-red-200 bg-red-50 p-4 text-sm text-red-700"
        >
          <AlertCircle className="h-4 w-4 shrink-0" aria-hidden="true" />
          <span>{actionError instanceof ApiError ? actionError.message : 'Action failed.'}</span>
        </div>
      )}

      {userQuery.isLoading && <DashboardLoadingState label="Loading user details..." />}

      {userQuery.isError && (
        <DashboardErrorState
          title="Unable to load user"
          message={userQuery.error instanceof ApiError ? userQuery.error.message : 'Failed to load user.'}
          onRetry={() => userQuery.refetch()}
        />
      )}

      {userQuery.data && (
        <>
          <section className="rounded-xl border border-slate-200 bg-white p-6 shadow-xs">
            <div className="flex flex-col gap-4 sm:flex-row sm:items-start sm:justify-between">
              <div>
                <div className="flex flex-wrap items-center gap-2.5">
                  <h1 className="text-xl font-semibold text-slate-900">{userQuery.data.fullName}</h1>
                  <span className="inline-flex items-center rounded-md bg-indigo-50 px-2 py-0.5 text-xs font-medium text-indigo-700 ring-1 ring-indigo-600/20 ring-inset">
                    {ROLE_LABELS[userQuery.data.role]}
                  </span>
                  <span
                    className={`inline-flex items-center rounded-md px-2 py-0.5 text-xs font-medium ring-1 ring-inset ${
                      userQuery.data.active
                        ? 'bg-emerald-50 text-emerald-700 ring-emerald-600/20'
                        : 'bg-slate-100 text-slate-600 ring-slate-500/20'
                    }`}
                  >
                    {userQuery.data.active ? 'Active' : 'Inactive'}
                  </span>
                </div>
                <p className="mt-1 text-sm text-slate-600">{userQuery.data.email}</p>
                <p className="mt-1 font-mono text-xs text-slate-500">ID: {userQuery.data.id}</p>
              </div>
              {userQuery.data.active ? (
                <button
                  type="button"
                  onClick={() => setConfirmDeactivate(true)}
                  className="inline-flex items-center gap-1.5 rounded-lg border border-red-300 bg-white px-3.5 py-2 text-xs font-medium text-red-700 hover:bg-red-50"
                >
                  <UserX className="h-3.5 w-3.5" aria-hidden="true" />
                  Deactivate Account
                </button>
              ) : (
                <button
                  type="button"
                  onClick={() => setConfirmReactivate(true)}
                  className="inline-flex items-center gap-1.5 rounded-lg border border-emerald-300 bg-emerald-50 px-3.5 py-2 text-xs font-medium text-emerald-800 hover:bg-emerald-100"
                >
                  <UserCheck className="h-3.5 w-3.5" aria-hidden="true" />
                  Reactivate Account
                </button>
              )}
            </div>

            <dl className="mt-5 grid grid-cols-1 gap-4 border-t border-slate-100 pt-4 text-xs sm:grid-cols-4">
              <div>
                <dt className="text-slate-500">Account Status</dt>
                <dd className="mt-1 font-semibold text-slate-900">
                  {userQuery.data.active ? 'Active' : 'Inactive'}
                </dd>
              </div>
              <div>
                <dt className="text-slate-500">Assigned Manager</dt>
                <dd className="mt-1 text-slate-800">
                  {currentManagerId
                    ? (availableManagers.find((m) => m.id === currentManagerId)?.fullName ?? currentManagerId)
                    : '—'}
                </dd>
              </div>
              <div>
                <dt className="text-slate-500">Created At</dt>
                <dd className="mt-1 text-slate-800">{formatDateTime(userQuery.data.createdAt)}</dd>
              </div>
              <div>
                <dt className="text-slate-500">Updated At</dt>
                <dd className="mt-1 text-slate-800">{formatDateTime(userQuery.data.updatedAt)}</dd>
              </div>
            </dl>
          </section>

          <div className="grid grid-cols-1 gap-6 lg:grid-cols-2">
            <form
              onSubmit={form.handleSubmit((values) => updateMutation.mutate(values))}
              noValidate
              className="rounded-xl border border-slate-200 bg-white p-6 shadow-xs"
            >
              <h2 className="text-sm font-semibold text-slate-900">Edit User Profile</h2>
              <div className="mt-4 space-y-3">
                <div>
                  <label htmlFor="edit-emp-name" className="block text-xs font-medium text-slate-700">
                    Full Name
                  </label>
                  <input
                    id="edit-emp-name"
                    type="text"
                    {...form.register('fullName')}
                    className="mt-1 block w-full rounded-lg border border-slate-300 px-3 py-1.5 text-sm"
                  />
                  {form.formState.errors.fullName && (
                    <p className="mt-1 text-xs text-red-600">{form.formState.errors.fullName.message}</p>
                  )}
                </div>
                <div>
                  <label htmlFor="edit-emp-email" className="block text-xs font-medium text-slate-700">
                    Email
                  </label>
                  <input
                    id="edit-emp-email"
                    type="email"
                    {...form.register('email')}
                    className="mt-1 block w-full rounded-lg border border-slate-300 px-3 py-1.5 text-sm"
                  />
                  {form.formState.errors.email && (
                    <p className="mt-1 text-xs text-red-600">{form.formState.errors.email.message}</p>
                  )}
                </div>
                <div>
                  <label htmlFor="edit-emp-mgr" className="block text-xs font-medium text-slate-700">
                    Assigned Manager (optional)
                  </label>
                  <select
                    id="edit-emp-mgr"
                    disabled={managersQuery.isLoading}
                    {...form.register('managerId')}
                    className="mt-1 block w-full rounded-lg border border-slate-300 bg-white px-3 py-1.5 text-sm disabled:bg-slate-50"
                  >
                    <option value="">No Manager</option>
                    {currentManagerMissingFromActive && currentManagerId && (
                      <option value={currentManagerId}>Current Manager ({currentManagerId})</option>
                    )}
                    {availableManagers.map((m) => (
                      <option key={m.id} value={m.id}>
                        {m.fullName} ({m.email})
                      </option>
                    ))}
                  </select>
                  {managersQuery.isError && (
                    <div className="mt-1 flex items-center justify-between text-xs text-red-600">
                      <span>Unable to load active managers.</span>
                      <button
                        type="button"
                        onClick={() => managersQuery.refetch()}
                        className="font-medium underline"
                      >
                        Retry
                      </button>
                    </div>
                  )}
                  {form.formState.errors.managerId && (
                    <p className="mt-1 text-xs text-red-600">{form.formState.errors.managerId.message}</p>
                  )}
                </div>
              </div>
              <div className="mt-4 flex justify-end">
                <button
                  type="submit"
                  disabled={updateMutation.isPending}
                  className="rounded-lg bg-indigo-600 px-4 py-2 text-xs font-medium text-white hover:bg-indigo-700 disabled:opacity-60"
                >
                  Save Profile
                </button>
              </div>
            </form>

            <section className="rounded-xl border border-slate-200 bg-white p-6 shadow-xs">
              <h2 className="text-sm font-semibold text-slate-900">Role Assignment</h2>
              <p className="mt-1 text-xs text-slate-500">
                Role updates apply immediately across the user&apos;s active sessions.
              </p>
              <div className="mt-4 space-y-3">
                <div>
                  <label htmlFor="assign-role" className="block text-xs font-medium text-slate-700">
                    New Role
                  </label>
                  <select
                    id="assign-role"
                    value={selectedRole}
                    onChange={(e) => setSelectedRole(e.target.value as EmployeeRole)}
                    className="mt-1 block w-full rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm"
                  >
                    {EMPLOYEE_ROLES.map((r) => (
                      <option key={r} value={r}>
                        {ROLE_LABELS[r]}
                      </option>
                    ))}
                  </select>
                </div>
                <div className="flex justify-end pt-2">
                  <button
                    type="button"
                    onClick={() => setConfirmRole(true)}
                    className="rounded-lg border border-slate-300 bg-white px-4 py-2 text-xs font-medium text-slate-700 hover:bg-slate-50"
                  >
                    Change Role
                  </button>
                </div>
              </div>
            </section>
          </div>
        </>
      )}

      {confirmRole && userQuery.data && (
        <div
          className="fixed inset-0 z-50 flex items-center justify-center bg-slate-900/40 p-4"
          role="dialog"
          aria-modal="true"
          aria-labelledby="user-role-modal-title"
          onKeyDown={(e) => {
            if (e.key === 'Escape' && !roleMutation.isPending) setConfirmRole(false);
          }}
        >
          <div className="w-full max-w-md rounded-xl border border-slate-200 bg-white p-6 shadow-lg">
            <h2 id="user-role-modal-title" className="text-base font-semibold text-slate-900">
              Confirm Role Change
            </h2>
            <p className="mt-2 text-sm text-slate-600">
              Assign <span className="font-semibold text-slate-900">{ROLE_LABELS[selectedRole]}</span> to{' '}
              {userQuery.data.email}?
            </p>
            {roleMutation.error && (
              <div role="alert" className="mt-3 rounded-lg border border-red-200 bg-red-50 p-3 text-xs text-red-700">
                {roleMutation.error instanceof ApiError ? roleMutation.error.message : 'Unable to update role.'}
              </div>
            )}
            <div className="mt-5 flex justify-end gap-2.5">
              <button
                type="button"
                disabled={roleMutation.isPending}
                onClick={() => setConfirmRole(false)}
                className="rounded-lg border border-slate-300 bg-white px-3.5 py-2 text-xs font-medium text-slate-700 disabled:opacity-60"
              >
                Cancel
              </button>
              <button
                type="button"
                disabled={roleMutation.isPending}
                onClick={() => roleMutation.mutate(selectedRole)}
                className="rounded-lg bg-indigo-600 px-3.5 py-2 text-xs font-medium text-white hover:bg-indigo-700 disabled:opacity-60"
              >
                Confirm Role Change
              </button>
            </div>
          </div>
        </div>
      )}

      {confirmDeactivate && userQuery.data && (
        <div
          className="fixed inset-0 z-50 flex items-center justify-center bg-slate-900/40 p-4"
          role="dialog"
          aria-modal="true"
          aria-labelledby="user-deactivate-modal-title"
          onKeyDown={(e) => {
            if (e.key === 'Escape' && !deactivateMutation.isPending) setConfirmDeactivate(false);
          }}
        >
          <div className="w-full max-w-md rounded-xl border border-slate-200 bg-white p-6 shadow-lg">
            <h2 id="user-deactivate-modal-title" className="text-base font-semibold text-slate-900">
              Deactivate Account
            </h2>
            <p className="mt-2 text-sm text-slate-600">
              Deactivate <span className="font-medium text-slate-900">{userQuery.data.email}</span>? Their active
              tokens will immediately stop working.
            </p>
            {deactivateMutation.error && (
              <div role="alert" className="mt-3 rounded-lg border border-red-200 bg-red-50 p-3 text-xs text-red-700">
                {deactivateMutation.error instanceof ApiError ? deactivateMutation.error.message : 'Unable to deactivate user.'}
              </div>
            )}
            <div className="mt-5 flex justify-end gap-2.5">
              <button
                type="button"
                disabled={deactivateMutation.isPending}
                onClick={() => setConfirmDeactivate(false)}
                className="rounded-lg border border-slate-300 bg-white px-3.5 py-2 text-xs font-medium text-slate-700 disabled:opacity-60"
              >
                Cancel
              </button>
              <button
                type="button"
                disabled={deactivateMutation.isPending}
                onClick={() => deactivateMutation.mutate()}
                className="rounded-lg bg-red-600 px-3.5 py-2 text-xs font-medium text-white hover:bg-red-700 disabled:opacity-60"
              >
                Confirm Deactivate
              </button>
            </div>
          </div>
        </div>
      )}

      {confirmReactivate && userQuery.data && (
        <div
          className="fixed inset-0 z-50 flex items-center justify-center bg-slate-900/40 p-4"
          role="dialog"
          aria-modal="true"
          aria-labelledby="user-reactivate-modal-title"
          onKeyDown={(e) => {
            if (e.key === 'Escape' && !reactivateMutation.isPending) setConfirmReactivate(false);
          }}
        >
          <div className="w-full max-w-md rounded-xl border border-slate-200 bg-white p-6 shadow-lg">
            <h2 id="user-reactivate-modal-title" className="text-base font-semibold text-slate-900">
              Reactivate Account
            </h2>
            <p className="mt-2 text-sm text-slate-600">
              Reactivate <span className="font-medium text-slate-900">{userQuery.data.email}</span>? They will be able
              to sign in again with their existing credentials.
            </p>
            {reactivateMutation.error && (
              <div role="alert" className="mt-3 rounded-lg border border-red-200 bg-red-50 p-3 text-xs text-red-700">
                {reactivateMutation.error instanceof ApiError ? reactivateMutation.error.message : 'Unable to reactivate user.'}
              </div>
            )}
            <div className="mt-5 flex justify-end gap-2.5">
              <button
                type="button"
                disabled={reactivateMutation.isPending}
                onClick={() => setConfirmReactivate(false)}
                className="rounded-lg border border-slate-300 bg-white px-3.5 py-2 text-xs font-medium text-slate-700 disabled:opacity-60"
              >
                Cancel
              </button>
              <button
                type="button"
                disabled={reactivateMutation.isPending}
                onClick={() => reactivateMutation.mutate()}
                className="rounded-lg bg-emerald-600 px-3.5 py-2 text-xs font-medium text-white hover:bg-emerald-700 disabled:opacity-60"
              >
                Confirm Reactivate
              </button>
            </div>
          </div>
        </div>
      )}
    </div>
  );
}
