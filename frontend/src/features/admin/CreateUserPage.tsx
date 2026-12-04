import { zodResolver } from '@hookform/resolvers/zod';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { AlertCircle, ArrowLeft } from 'lucide-react';
import { useForm } from 'react-hook-form';
import { Link, useNavigate } from 'react-router-dom';
import { z } from 'zod';
import { adminService } from '../../services/adminService';
import { ApiError } from '../../services/apiClient';
import { EMPLOYEE_ROLES, ROLE_LABELS } from '../../types/auth';

const createUserSchema = z.object({
  fullName: z.string().trim().min(1, 'Full name is required').max(100, 'Max 100 characters'),
  email: z.string().trim().min(1, 'Email is required').email('Enter a valid email').max(150),
  password: z
    .string()
    .min(8, 'Password must be between 8 and 72 characters')
    .max(72, 'Password must be between 8 and 72 characters'),
  role: z.enum(EMPLOYEE_ROLES),
  managerId: z
    .string()
    .trim()
    .optional()
    .refine((val) => !val || z.string().uuid().safeParse(val).success, 'Manager ID must be a valid UUID'),
});

type CreateUserValues = z.infer<typeof createUserSchema>;

export function CreateUserPage() {
  const navigate = useNavigate();
  const queryClient = useQueryClient();

  const managersQuery = useQuery({
    queryKey: ['admin', 'active-managers'],
    queryFn: () => adminService.listActiveManagers(),
  });

  const {
    register,
    handleSubmit,
    formState: { errors },
  } = useForm<CreateUserValues>({
    resolver: zodResolver(createUserSchema),
    defaultValues: {
      fullName: '',
      email: '',
      password: '',
      role: 'EMPLOYEE',
      managerId: '',
    },
  });

  const mutation = useMutation({
    mutationFn: (values: CreateUserValues) =>
      adminService.provisionUser({
        fullName: values.fullName.trim(),
        email: values.email.trim(),
        password: values.password,
        role: values.role,
        managerId: values.managerId?.trim() ? values.managerId.trim() : null,
      }),
    onSuccess: (created) => {
      queryClient.invalidateQueries({ queryKey: ['admin', 'users'] });
      queryClient.invalidateQueries({ queryKey: ['admin', 'employees'] });
      queryClient.invalidateQueries({ queryKey: ['dashboard', 'admin'] });
      navigate('/admin/users', {
        replace: true,
        state: { notice: `Created ${ROLE_LABELS[created.role]} account for ${created.email} (ID: ${created.id}).` },
      });
    },
  });

  return (
    <div className="space-y-6">
      <div>
        <Link
          to="/admin/users"
          className="inline-flex items-center gap-1 text-xs font-medium text-slate-600 hover:text-slate-900"
        >
          <ArrowLeft className="h-3.5 w-3.5" aria-hidden="true" />
          Back to users
        </Link>
        <h1 className="mt-2 text-xl font-semibold text-slate-900">Create User Account</h1>
        <p className="mt-1 text-sm text-slate-600">
          Provision a new ProcureFlow user with any supported role.
        </p>
      </div>

      <form
        onSubmit={handleSubmit((values) => mutation.mutate(values))}
        noValidate
        className="max-w-2xl rounded-xl border border-slate-200 bg-white p-6 shadow-xs"
      >
        {mutation.isError && (
          <div
            role="alert"
            className="mb-4 flex items-center gap-2 rounded-lg border border-red-200 bg-red-50 p-3 text-sm text-red-700"
          >
            <AlertCircle className="h-4 w-4 shrink-0" aria-hidden="true" />
            <span>{mutation.error instanceof ApiError ? mutation.error.message : 'Unable to create user.'}</span>
          </div>
        )}

        <div className="grid grid-cols-1 gap-4 sm:grid-cols-2">
          <div className="sm:col-span-2">
            <label htmlFor="user-name" className="block text-sm font-medium text-slate-700">
              Full Name
            </label>
            <input
              id="user-name"
              type="text"
              {...register('fullName')}
              className="mt-1.5 block w-full rounded-lg border border-slate-300 px-3 py-2 text-sm"
            />
            {errors.fullName && <p className="mt-1 text-xs text-red-600">{errors.fullName.message}</p>}
          </div>

          <div>
            <label htmlFor="user-email" className="block text-sm font-medium text-slate-700">
              Corporate Email
            </label>
            <input
              id="user-email"
              type="email"
              {...register('email')}
              className="mt-1.5 block w-full rounded-lg border border-slate-300 px-3 py-2 text-sm"
            />
            {errors.email && <p className="mt-1 text-xs text-red-600">{errors.email.message}</p>}
          </div>

          <div>
            <label htmlFor="user-password" className="block text-sm font-medium text-slate-700">
              Initial Password
            </label>
            <input
              id="user-password"
              type="password"
              autoComplete="new-password"
              {...register('password')}
              className="mt-1.5 block w-full rounded-lg border border-slate-300 px-3 py-2 text-sm"
            />
            {errors.password && <p className="mt-1 text-xs text-red-600">{errors.password.message}</p>}
          </div>

          <div>
            <label htmlFor="user-role" className="block text-sm font-medium text-slate-700">
              Role
            </label>
            <select
              id="user-role"
              {...register('role')}
              className="mt-1.5 block w-full rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm"
            >
              {EMPLOYEE_ROLES.map((r) => (
                <option key={r} value={r}>
                  {ROLE_LABELS[r]}
                </option>
              ))}
            </select>
          </div>

          <div>
            <label htmlFor="user-manager" className="block text-sm font-medium text-slate-700">
              Assigned Manager (optional)
            </label>
            <select
              id="user-manager"
              disabled={managersQuery.isLoading}
              {...register('managerId')}
              className="mt-1.5 block w-full rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm disabled:bg-slate-50"
            >
              <option value="">No Manager</option>
              {(managersQuery.data ?? []).map((m) => (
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
            {errors.managerId && <p className="mt-1 text-xs text-red-600">{errors.managerId.message}</p>}
          </div>
        </div>

        <div className="mt-6 flex justify-end gap-3 border-t border-slate-100 pt-4">
          <Link
            to="/admin/users"
            className="rounded-lg border border-slate-300 bg-white px-4 py-2 text-sm font-medium text-slate-700 hover:bg-slate-50"
          >
            Cancel
          </Link>
          <button
            type="submit"
            disabled={mutation.isPending}
            className="rounded-lg bg-indigo-600 px-4 py-2 text-sm font-medium text-white hover:bg-indigo-700 disabled:opacity-60"
          >
            {mutation.isPending ? 'Creating...' : 'Create User'}
          </button>
        </div>
      </form>
    </div>
  );
}
