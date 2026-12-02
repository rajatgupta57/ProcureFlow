import { zodResolver } from '@hookform/resolvers/zod';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { AlertCircle, CheckCircle2, Info, Plus, Search, UserCog } from 'lucide-react';
import { useState } from 'react';
import { useForm } from 'react-hook-form';
import { Link, useLocation } from 'react-router-dom';
import { z } from 'zod';
import { DashboardErrorState, DashboardLoadingState, EmptyState } from '../../components/common/StatePanels';
import { formatDateTime } from '../../lib/format';
import { adminService } from '../../services/adminService';
import { ApiError } from '../../services/apiClient';
import { EMPLOYEE_ROLES, ROLE_LABELS } from '../../types/auth';

const roleLookupSchema = z.object({
  userId: z.string().trim().uuid('Enter a valid user UUID'),
  role: z.enum(EMPLOYEE_ROLES),
});

export function UsersListPage() {
  const location = useLocation();
  const queryClient = useQueryClient();
  const initialNotice = (location.state as { notice?: string } | null)?.notice ?? null;

  const [searchTerm, setSearchTerm] = useState('');
  const [showRoleTool, setShowRoleTool] = useState(false);
  const [notice, setNotice] = useState<string | null>(initialNotice);
  const [pendingRoleChange, setPendingRoleChange] = useState<z.infer<typeof roleLookupSchema> | null>(null);

  const employeesQuery = useQuery({
    queryKey: ['admin', 'employees'],
    queryFn: () => adminService.listEmployees(),
  });

  const roleForm = useForm<z.infer<typeof roleLookupSchema>>({
    resolver: zodResolver(roleLookupSchema),
    defaultValues: { userId: '', role: 'EMPLOYEE' },
  });

  const roleMutation = useMutation({
    mutationFn: (values: z.infer<typeof roleLookupSchema>) =>
      adminService.updateUserRole(values.userId, { role: values.role }),
    onSuccess: (updated) => {
      setPendingRoleChange(null);
      setShowRoleTool(false);
      roleForm.reset();
      setNotice(`Updated ${updated.email} to ${ROLE_LABELS[updated.role]}.`);
      queryClient.invalidateQueries({ queryKey: ['admin', 'employees'] });
      queryClient.invalidateQueries({ queryKey: ['dashboard', 'admin'] });
    },
  });

  const filtered = (employeesQuery.data ?? []).filter((emp) => {
    const q = searchTerm.trim().toLowerCase();
    if (!q) return true;
    return emp.fullName.toLowerCase().includes(q) || emp.email.toLowerCase().includes(q);
  });

  return (
    <div className="space-y-6">
      <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
        <div>
          <h1 className="text-xl font-semibold text-slate-900">Users & Employees</h1>
          <p className="mt-1 text-sm text-slate-600">
            Provision user accounts, manage employee profiles, and assign platform roles.
          </p>
        </div>
        <div className="flex flex-wrap items-center gap-2">
          <button
            type="button"
            onClick={() => setShowRoleTool((v) => !v)}
            className="inline-flex items-center gap-1.5 rounded-lg border border-slate-300 bg-white px-3.5 py-2 text-sm font-medium text-slate-700 hover:bg-slate-50"
          >
            <UserCog className="h-4 w-4" aria-hidden="true" />
            Update Role by ID
          </button>
          <Link
            to="/admin/users/new"
            className="inline-flex items-center gap-1.5 rounded-lg bg-indigo-600 px-4 py-2 text-sm font-medium text-white hover:bg-indigo-700"
          >
            <Plus className="h-4 w-4" aria-hidden="true" />
            Create User
          </Link>
        </div>
      </div>

      <div className="flex items-start gap-2.5 rounded-xl border border-indigo-200 bg-indigo-50 p-4 text-xs text-indigo-800">
        <Info className="mt-0.5 h-4 w-4 shrink-0" aria-hidden="true" />
        <span>
          Backend note: <code>GET /api/v1/employees</code> lists active <code>EMPLOYEE</code> accounts only. Use
          Create User to provision any role, or Update Role by ID to update non-employee accounts.
        </span>
      </div>

      {notice && (
        <div
          role="status"
          className="flex items-center gap-2 rounded-xl border border-emerald-200 bg-emerald-50 p-4 text-sm text-emerald-800"
        >
          <CheckCircle2 className="h-4 w-4 shrink-0 text-emerald-600" aria-hidden="true" />
          <span>{notice}</span>
        </div>
      )}

      {roleMutation.isError && (
        <div
          role="alert"
          className="flex items-center gap-2 rounded-xl border border-red-200 bg-red-50 p-4 text-sm text-red-700"
        >
          <AlertCircle className="h-4 w-4 shrink-0" aria-hidden="true" />
          <span>{roleMutation.error instanceof ApiError ? roleMutation.error.message : 'Unable to update role.'}</span>
        </div>
      )}

      {showRoleTool && (
        <form
          onSubmit={roleForm.handleSubmit((values) => setPendingRoleChange(values))}
          noValidate
          className="rounded-xl border border-slate-200 bg-white p-5 shadow-xs"
        >
          <h2 className="text-sm font-semibold text-slate-900">Update Any User Role by ID</h2>
          <div className="mt-3 grid grid-cols-1 gap-3 sm:grid-cols-3">
            <div>
              <label htmlFor="role-user-id" className="block text-xs font-medium text-slate-700">
                User UUID
              </label>
              <input
                id="role-user-id"
                type="text"
                placeholder="UUID"
                {...roleForm.register('userId')}
                className="mt-1 block w-full rounded-lg border border-slate-300 px-3 py-1.5 font-mono text-xs"
              />
              {roleForm.formState.errors.userId && (
                <p className="mt-1 text-xs text-red-600">{roleForm.formState.errors.userId.message}</p>
              )}
            </div>
            <div>
              <label htmlFor="role-select" className="block text-xs font-medium text-slate-700">
                New Role
              </label>
              <select
                id="role-select"
                {...roleForm.register('role')}
                className="mt-1 block w-full rounded-lg border border-slate-300 bg-white px-3 py-1.5 text-sm"
              >
                {EMPLOYEE_ROLES.map((r) => (
                  <option key={r} value={r}>
                    {ROLE_LABELS[r]}
                  </option>
                ))}
              </select>
            </div>
            <div className="flex items-end">
              <button
                type="submit"
                className="rounded-lg bg-indigo-600 px-4 py-1.5 text-xs font-medium text-white hover:bg-indigo-700"
              >
                Update Role
              </button>
            </div>
          </div>
        </form>
      )}

      <div className="rounded-xl border border-slate-200 bg-white p-4 shadow-xs">
        <label htmlFor="emp-search" className="sr-only">
          Search employees
        </label>
        <div className="relative max-w-sm">
          <Search className="pointer-events-none absolute top-1/2 left-3 h-4 w-4 -translate-y-1/2 text-slate-400" />
          <input
            id="emp-search"
            type="text"
            placeholder="Search by name or email..."
            value={searchTerm}
            onChange={(e) => setSearchTerm(e.target.value)}
            className="block w-full rounded-lg border border-slate-300 py-1.5 pr-3 pl-9 text-sm text-slate-900 focus:border-indigo-600 focus:outline-none"
          />
        </div>
      </div>

      {employeesQuery.isLoading && <DashboardLoadingState label="Loading active employees..." />}

      {employeesQuery.isError && (
        <DashboardErrorState
          title="Unable to load employees"
          message={employeesQuery.error instanceof ApiError ? employeesQuery.error.message : 'Failed to load employees.'}
          onRetry={() => employeesQuery.refetch()}
        />
      )}

      {employeesQuery.data && (
        <section className="rounded-xl border border-slate-200 bg-white p-5 shadow-xs">
          {filtered.length === 0 ? (
            <EmptyState
              title="No active employees found"
              description="Provision a new user or adjust your search filter."
            />
          ) : (
            <div className="overflow-x-auto">
              <table className="min-w-full divide-y divide-slate-200 text-left text-sm">
                <thead>
                  <tr className="text-xs font-medium tracking-wide text-slate-500 uppercase">
                    <th className="py-2.5 pr-4">Full Name</th>
                    <th className="py-2.5 pr-4">Email</th>
                    <th className="py-2.5 pr-4">Status</th>
                    <th className="py-2.5 pr-4">Manager ID</th>
                    <th className="py-2.5">Created</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-100">
                  {filtered.map((emp) => (
                    <tr key={emp.id} className="hover:bg-slate-50">
                      <td className="py-3 pr-4 font-medium text-indigo-700">
                        <Link to={`/admin/users/${emp.id}`} className="hover:underline">
                          {emp.fullName}
                        </Link>
                      </td>
                      <td className="py-3 pr-4 text-slate-700">{emp.email}</td>
                      <td className="py-3 pr-4">
                        <span className="inline-flex items-center rounded-md bg-emerald-50 px-2 py-0.5 text-xs font-medium text-emerald-700 ring-1 ring-emerald-600/20 ring-inset">
                          {emp.active ? 'Active' : 'Inactive'}
                        </span>
                      </td>
                      <td className="py-3 pr-4 font-mono text-xs text-slate-500">
                        {emp.managerId ?? '—'}
                      </td>
                      <td className="py-3 text-slate-500">{formatDateTime(emp.createdAt)}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}
        </section>
      )}

      {pendingRoleChange && (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-slate-900/40 p-4" role="dialog" aria-modal="true">
          <div className="w-full max-w-md rounded-xl border border-slate-200 bg-white p-6 shadow-lg">
            <h2 className="text-base font-semibold text-slate-900">Confirm Role Update</h2>
            <p className="mt-2 text-sm text-slate-600">
              Change role of user <span className="font-mono text-xs">{pendingRoleChange.userId}</span> to{' '}
              <span className="font-semibold text-slate-900">{ROLE_LABELS[pendingRoleChange.role]}</span>?
            </p>
            <div className="mt-5 flex justify-end gap-2.5">
              <button
                type="button"
                onClick={() => setPendingRoleChange(null)}
                className="rounded-lg border border-slate-300 bg-white px-3.5 py-2 text-xs font-medium text-slate-700"
              >
                Cancel
              </button>
              <button
                type="button"
                disabled={roleMutation.isPending}
                onClick={() => roleMutation.mutate(pendingRoleChange)}
                className="rounded-lg bg-indigo-600 px-3.5 py-2 text-xs font-medium text-white hover:bg-indigo-700 disabled:opacity-60"
              >
                Confirm Role Change
              </button>
            </div>
          </div>
        </div>
      )}
    </div>
  );
}
