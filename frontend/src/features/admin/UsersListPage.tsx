import { zodResolver } from '@hookform/resolvers/zod';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { AlertCircle, CheckCircle2, ChevronLeft, ChevronRight, Plus, Search, UserCog } from 'lucide-react';
import { useState } from 'react';
import { useForm } from 'react-hook-form';
import { Link, useLocation } from 'react-router-dom';
import { z } from 'zod';
import { DashboardErrorState, DashboardLoadingState, EmptyState } from '../../components/common/StatePanels';
import { formatDateTime } from '../../lib/format';
import { adminService } from '../../services/adminService';
import { ApiError } from '../../services/apiClient';
import { EMPLOYEE_ROLES, ROLE_LABELS, type EmployeeRole } from '../../types/auth';

const PAGE_SIZE = 20;

const roleLookupSchema = z.object({
  userId: z.string().trim().uuid('Enter a valid user UUID'),
  role: z.enum(EMPLOYEE_ROLES),
});

export function UsersListPage() {
  const location = useLocation();
  const queryClient = useQueryClient();
  const initialNotice = (location.state as { notice?: string } | null)?.notice ?? null;

  const [searchTerm, setSearchTerm] = useState('');
  const [roleFilter, setRoleFilter] = useState<EmployeeRole | ''>('');
  const [activeFilter, setActiveFilter] = useState<'' | 'true' | 'false'>('');
  const [page, setPage] = useState(0);
  const [showRoleTool, setShowRoleTool] = useState(false);
  const [notice, setNotice] = useState<string | null>(initialNotice);
  const [pendingRoleChange, setPendingRoleChange] = useState<z.infer<typeof roleLookupSchema> | null>(null);

  const activeParam = activeFilter === '' ? undefined : activeFilter === 'true';

  const usersQuery = useQuery({
    queryKey: ['admin', 'users', roleFilter, activeFilter, searchTerm.trim(), page],
    queryFn: () =>
      adminService.listUsers({
        role: roleFilter || undefined,
        active: activeParam,
        search: searchTerm.trim() || undefined,
        page,
        size: PAGE_SIZE,
      }),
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
      queryClient.invalidateQueries({ queryKey: ['admin', 'users'] });
      queryClient.invalidateQueries({ queryKey: ['admin', 'employees'] });
      queryClient.invalidateQueries({ queryKey: ['dashboard', 'admin'] });
    },
  });

  const users = usersQuery.data?.content ?? [];

  return (
    <div className="space-y-6">
      <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
        <div>
          <h1 className="text-xl font-semibold text-slate-900">Users & Roles</h1>
          <p className="mt-1 text-sm text-slate-600">
            Browse users across all platform roles, manage role assignments, and provision new accounts.
          </p>
        </div>
        <div className="flex flex-wrap items-center gap-2">
          <button
            type="button"
            onClick={() => setShowRoleTool((v) => !v)}
            className="inline-flex items-center gap-1.5 rounded-lg border border-slate-300 bg-white px-3.5 py-2 text-sm font-medium text-slate-700 hover:bg-slate-50"
          >
            <UserCog className="h-4 w-4" aria-hidden="true" />
            Quick Role Update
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
          <h2 className="text-sm font-semibold text-slate-900">Quick Role Assignment</h2>
          <div className="mt-3 grid grid-cols-1 gap-3 sm:grid-cols-3">
            <div>
              <label htmlFor="role-user-id" className="block text-xs font-medium text-slate-700">
                Select User
              </label>
              <select
                id="role-user-id"
                {...roleForm.register('userId')}
                className="mt-1 block w-full rounded-lg border border-slate-300 bg-white px-3 py-1.5 text-sm"
              >
                <option value="">Choose a user...</option>
                {users.map((u) => (
                  <option key={u.id} value={u.id}>
                    {u.fullName} ({u.email}) — {ROLE_LABELS[u.role]}
                  </option>
                ))}
              </select>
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

      <div className="flex flex-wrap items-end gap-3 rounded-xl border border-slate-200 bg-white p-4 shadow-xs">
        <div className="min-w-[220px] flex-1">
          <label htmlFor="user-search" className="block text-xs font-medium text-slate-600">
            Search
          </label>
          <div className="relative mt-1">
            <Search className="pointer-events-none absolute top-1/2 left-3 h-4 w-4 -translate-y-1/2 text-slate-400" />
            <input
              id="user-search"
              type="text"
              placeholder="Search by name or email..."
              value={searchTerm}
              onChange={(e) => {
                setSearchTerm(e.target.value);
                setPage(0);
              }}
              className="block w-full rounded-lg border border-slate-300 py-1.5 pr-3 pl-9 text-sm text-slate-900 focus:border-indigo-600 focus:outline-none"
            />
          </div>
        </div>
        <div>
          <label htmlFor="user-role-filter" className="block text-xs font-medium text-slate-600">
            Role
          </label>
          <select
            id="user-role-filter"
            value={roleFilter}
            onChange={(e) => {
              setRoleFilter(e.target.value as EmployeeRole | '');
              setPage(0);
            }}
            className="mt-1 rounded-lg border border-slate-300 bg-white px-3 py-1.5 text-xs text-slate-800"
          >
            <option value="">All Roles</option>
            {EMPLOYEE_ROLES.map((r) => (
              <option key={r} value={r}>
                {ROLE_LABELS[r]}
              </option>
            ))}
          </select>
        </div>
        <div>
          <label htmlFor="user-active-filter" className="block text-xs font-medium text-slate-600">
            Status
          </label>
          <select
            id="user-active-filter"
            value={activeFilter}
            onChange={(e) => {
              setActiveFilter(e.target.value as '' | 'true' | 'false');
              setPage(0);
            }}
            className="mt-1 rounded-lg border border-slate-300 bg-white px-3 py-1.5 text-xs text-slate-800"
          >
            <option value="">All Statuses</option>
            <option value="true">Active</option>
            <option value="false">Inactive</option>
          </select>
        </div>
      </div>

      {usersQuery.isLoading && <DashboardLoadingState label="Loading users..." />}

      {usersQuery.isError && (
        <DashboardErrorState
          title="Unable to load users"
          message={usersQuery.error instanceof ApiError ? usersQuery.error.message : 'Failed to load users.'}
          onRetry={() => usersQuery.refetch()}
        />
      )}

      {usersQuery.data && (
        <section className="rounded-xl border border-slate-200 bg-white p-5 shadow-xs">
          {users.length === 0 ? (
            <EmptyState
              title="No users found"
              description="Provision a new user or adjust your search and role filters."
            />
          ) : (
            <>
              <div className="overflow-x-auto">
                <table className="min-w-full divide-y divide-slate-200 text-left text-sm">
                  <thead>
                    <tr className="text-xs font-medium tracking-wide text-slate-500 uppercase">
                      <th className="py-2.5 pr-4">Full Name</th>
                      <th className="py-2.5 pr-4">Email</th>
                      <th className="py-2.5 pr-4">Role</th>
                      <th className="py-2.5 pr-4">Status</th>
                      <th className="py-2.5 pr-4">Manager ID</th>
                      <th className="py-2.5">Created</th>
                    </tr>
                  </thead>
                  <tbody className="divide-y divide-slate-100">
                    {users.map((u) => (
                      <tr key={u.id} className="hover:bg-slate-50">
                        <td className="py-3 pr-4 font-medium text-indigo-700">
                          <Link to={`/admin/users/${u.id}`} className="hover:underline">
                            {u.fullName}
                          </Link>
                        </td>
                        <td className="py-3 pr-4 text-slate-700">{u.email}</td>
                        <td className="py-3 pr-4">
                          <span className="inline-flex items-center rounded-md bg-indigo-50 px-2 py-0.5 text-xs font-medium text-indigo-700 ring-1 ring-indigo-600/20 ring-inset">
                            {ROLE_LABELS[u.role]}
                          </span>
                        </td>
                        <td className="py-3 pr-4">
                          <span
                            className={`inline-flex items-center rounded-md px-2 py-0.5 text-xs font-medium ring-1 ring-inset ${
                              u.active
                                ? 'bg-emerald-50 text-emerald-700 ring-emerald-600/20'
                                : 'bg-slate-100 text-slate-600 ring-slate-500/20'
                            }`}
                          >
                            {u.active ? 'Active' : 'Inactive'}
                          </span>
                        </td>
                        <td className="py-3 pr-4 font-mono text-xs text-slate-500">
                          {u.managerId ?? '—'}
                        </td>
                        <td className="py-3 text-slate-500">{formatDateTime(u.createdAt)}</td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>

              <div className="mt-4 flex flex-col items-center justify-between gap-3 border-t border-slate-100 pt-4 text-xs text-slate-600 sm:flex-row">
                <span>
                  Page {usersQuery.data.page + 1} of {Math.max(1, usersQuery.data.totalPages)} (
                  {usersQuery.data.totalElements} total)
                </span>
                <div className="flex items-center gap-2">
                  <button
                    type="button"
                    disabled={page === 0}
                    onClick={() => setPage((p) => Math.max(0, p - 1))}
                    className="inline-flex items-center gap-1 rounded-lg border border-slate-300 bg-white px-3 py-1.5 font-medium text-slate-700 hover:bg-slate-50 disabled:opacity-50"
                  >
                    <ChevronLeft className="h-3.5 w-3.5" aria-hidden="true" />
                    Previous
                  </button>
                  <button
                    type="button"
                    disabled={usersQuery.data.last}
                    onClick={() => setPage((p) => p + 1)}
                    className="inline-flex items-center gap-1 rounded-lg border border-slate-300 bg-white px-3 py-1.5 font-medium text-slate-700 hover:bg-slate-50 disabled:opacity-50"
                  >
                    Next
                    <ChevronRight className="h-3.5 w-3.5" aria-hidden="true" />
                  </button>
                </div>
              </div>
            </>
          )}
        </section>
      )}

      {pendingRoleChange && (
        <div
          className="fixed inset-0 z-50 flex items-center justify-center bg-slate-900/40 p-4"
          role="dialog"
          aria-modal="true"
          aria-labelledby="users-role-modal-title"
          onKeyDown={(e) => {
            if (e.key === 'Escape' && !roleMutation.isPending) setPendingRoleChange(null);
          }}
        >
          <div className="w-full max-w-md rounded-xl border border-slate-200 bg-white p-6 shadow-lg">
            <h2 id="users-role-modal-title" className="text-base font-semibold text-slate-900">
              Confirm Role Update
            </h2>
            <p className="mt-2 text-sm text-slate-600">
              Change role of user <span className="font-mono text-xs">{pendingRoleChange.userId}</span> to{' '}
              <span className="font-semibold text-slate-900">{ROLE_LABELS[pendingRoleChange.role]}</span>?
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
                onClick={() => setPendingRoleChange(null)}
                className="rounded-lg border border-slate-300 bg-white px-3.5 py-2 text-xs font-medium text-slate-700 disabled:opacity-60"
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
