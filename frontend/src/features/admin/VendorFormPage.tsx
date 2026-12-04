import { zodResolver } from '@hookform/resolvers/zod';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { AlertCircle, ArrowLeft } from 'lucide-react';
import { useEffect } from 'react';
import { useForm } from 'react-hook-form';
import { Link, useLocation, useNavigate, useParams } from 'react-router-dom';
import { z } from 'zod';
import { DashboardErrorState, DashboardLoadingState } from '../../components/common/StatePanels';
import { adminService } from '../../services/adminService';
import { ApiError } from '../../services/apiClient';

const vendorSchema = z.object({
  companyName: z.string().trim().min(1, 'Company name is required').max(255),
  contactPerson: z.string().max(150).optional(),
  email: z.string().trim().min(1, 'Email is required').email('Enter a valid email').max(255),
  phone: z
    .string()
    .max(20)
    .regex(/^$|^[+0-9() .-]{7,20}$/, 'Must be a valid phone number')
    .optional(),
  gstin: z
    .string()
    .max(15)
    .regex(/^$|^[0-9]{2}[A-Za-z]{5}[0-9]{4}[A-Za-z][1-9A-Za-z]Z[0-9A-Za-z]$/, 'Must be a valid 15-character GSTIN')
    .optional(),
  address: z.string().optional(),
  city: z.string().max(100).optional(),
  state: z.string().max(100).optional(),
  pincode: z
    .string()
    .max(10)
    .regex(/^$|^[A-Za-z0-9 -]{3,10}$/, 'Must be a valid postal code')
    .optional(),
});

type VendorFormValues = z.infer<typeof vendorSchema>;

export function VendorFormPage() {
  const { vendorId } = useParams<{ vendorId: string }>();
  const isEdit = Boolean(vendorId);
  const location = useLocation();
  const basePath = location.pathname.startsWith('/finance') ? '/finance/vendors' : '/admin/vendors';
  const navigate = useNavigate();
  const queryClient = useQueryClient();

  const vendorQuery = useQuery({
    queryKey: ['admin', 'vendors', 'detail', vendorId],
    queryFn: () => adminService.getVendor(vendorId!),
    enabled: isEdit,
  });

  const {
    register,
    handleSubmit,
    reset,
    formState: { errors },
  } = useForm<VendorFormValues>({
    resolver: zodResolver(vendorSchema),
    defaultValues: {
      companyName: '',
      contactPerson: '',
      email: '',
      phone: '',
      gstin: '',
      address: '',
      city: '',
      state: '',
      pincode: '',
    },
  });

  useEffect(() => {
    if (vendorQuery.data) {
      reset({
        companyName: vendorQuery.data.companyName,
        contactPerson: vendorQuery.data.contactPerson ?? '',
        email: vendorQuery.data.email,
        phone: vendorQuery.data.phone ?? '',
        gstin: vendorQuery.data.gstin ?? '',
        address: vendorQuery.data.address ?? '',
        city: vendorQuery.data.city ?? '',
        state: vendorQuery.data.state ?? '',
        pincode: vendorQuery.data.pincode ?? '',
      });
    }
  }, [vendorQuery.data, reset]);

  const mutation = useMutation({
    mutationFn: (values: VendorFormValues) => {
      const payload = {
        companyName: values.companyName.trim(),
        contactPerson: values.contactPerson?.trim() || undefined,
        email: values.email.trim(),
        phone: values.phone?.trim() || undefined,
        gstin: values.gstin?.trim() || undefined,
        address: values.address?.trim() || undefined,
        city: values.city?.trim() || undefined,
        state: values.state?.trim() || undefined,
        pincode: values.pincode?.trim() || undefined,
      };
      return isEdit
        ? adminService.updateVendor(vendorId!, payload)
        : adminService.createVendor(payload);
    },
    onSuccess: (saved) => {
      queryClient.invalidateQueries({ queryKey: ['admin', 'vendors'] });
      queryClient.invalidateQueries({ queryKey: ['finance', 'vendors'] });
      queryClient.invalidateQueries({ queryKey: ['dashboard', 'admin'] });
      queryClient.invalidateQueries({ queryKey: ['dashboard', 'finance'] });
      navigate(`${basePath}/${saved.id}`, {
        replace: true,
        state: { notice: isEdit ? 'Vendor updated.' : `Vendor ${saved.companyName} created.` },
      });
    },
  });

  if (isEdit && vendorQuery.isLoading) {
    return <DashboardLoadingState label="Loading vendor..." />;
  }

  if (isEdit && vendorQuery.isError) {
    return (
      <DashboardErrorState
        title="Unable to load vendor"
        message={vendorQuery.error instanceof ApiError ? vendorQuery.error.message : 'Failed to load vendor.'}
        onRetry={() => vendorQuery.refetch()}
      />
    );
  }

  return (
    <div className="space-y-6">
      <div>
        <Link
          to={isEdit ? `${basePath}/${vendorId}` : basePath}
          className="inline-flex items-center gap-1 text-xs font-medium text-slate-600 hover:text-slate-900"
        >
          <ArrowLeft className="h-3.5 w-3.5" aria-hidden="true" />
          Back
        </Link>
        <h1 className="mt-2 text-xl font-semibold text-slate-900">
          {isEdit ? 'Edit Vendor' : 'New Vendor'}
        </h1>
      </div>

      <form
        onSubmit={handleSubmit((values) => mutation.mutate(values))}
        noValidate
        className="max-w-3xl rounded-xl border border-slate-200 bg-white p-6 shadow-xs"
      >
        {mutation.isError && (
          <div
            role="alert"
            className="mb-4 flex items-center gap-2 rounded-lg border border-red-200 bg-red-50 p-3 text-sm text-red-700"
          >
            <AlertCircle className="h-4 w-4 shrink-0" aria-hidden="true" />
            <span>{mutation.error instanceof ApiError ? mutation.error.message : 'Unable to save vendor.'}</span>
          </div>
        )}

        <div className="grid grid-cols-1 gap-4 sm:grid-cols-2">
          <div>
            <label htmlFor="v-company" className="block text-sm font-medium text-slate-700">
              Company Name
            </label>
            <input
              id="v-company"
              type="text"
              {...register('companyName')}
              className="mt-1.5 block w-full rounded-lg border border-slate-300 px-3 py-2 text-sm"
            />
            {errors.companyName && <p className="mt-1 text-xs text-red-600">{errors.companyName.message}</p>}
          </div>

          <div>
            <label htmlFor="v-email" className="block text-sm font-medium text-slate-700">
              Billing Email
            </label>
            <input
              id="v-email"
              type="email"
              {...register('email')}
              className="mt-1.5 block w-full rounded-lg border border-slate-300 px-3 py-2 text-sm"
            />
            {errors.email && <p className="mt-1 text-xs text-red-600">{errors.email.message}</p>}
          </div>

          <div>
            <label htmlFor="v-contact" className="block text-sm font-medium text-slate-700">
              Contact Person
            </label>
            <input
              id="v-contact"
              type="text"
              {...register('contactPerson')}
              className="mt-1.5 block w-full rounded-lg border border-slate-300 px-3 py-2 text-sm"
            />
          </div>

          <div>
            <label htmlFor="v-phone" className="block text-sm font-medium text-slate-700">
              Phone
            </label>
            <input
              id="v-phone"
              type="text"
              {...register('phone')}
              className="mt-1.5 block w-full rounded-lg border border-slate-300 px-3 py-2 text-sm"
            />
            {errors.phone && <p className="mt-1 text-xs text-red-600">{errors.phone.message}</p>}
          </div>

          <div>
            <label htmlFor="v-gstin" className="block text-sm font-medium text-slate-700">
              GSTIN (optional)
            </label>
            <input
              id="v-gstin"
              type="text"
              placeholder="15-char GSTIN"
              {...register('gstin')}
              className="mt-1.5 block w-full rounded-lg border border-slate-300 px-3 py-2 font-mono text-xs"
            />
            {errors.gstin && <p className="mt-1 text-xs text-red-600">{errors.gstin.message}</p>}
          </div>

          <div>
            <label htmlFor="v-pincode" className="block text-sm font-medium text-slate-700">
              Pincode
            </label>
            <input
              id="v-pincode"
              type="text"
              {...register('pincode')}
              className="mt-1.5 block w-full rounded-lg border border-slate-300 px-3 py-2 text-sm"
            />
            {errors.pincode && <p className="mt-1 text-xs text-red-600">{errors.pincode.message}</p>}
          </div>

          <div>
            <label htmlFor="v-city" className="block text-sm font-medium text-slate-700">
              City
            </label>
            <input
              id="v-city"
              type="text"
              {...register('city')}
              className="mt-1.5 block w-full rounded-lg border border-slate-300 px-3 py-2 text-sm"
            />
          </div>

          <div>
            <label htmlFor="v-state" className="block text-sm font-medium text-slate-700">
              State
            </label>
            <input
              id="v-state"
              type="text"
              {...register('state')}
              className="mt-1.5 block w-full rounded-lg border border-slate-300 px-3 py-2 text-sm"
            />
          </div>

          <div className="sm:col-span-2">
            <label htmlFor="v-address" className="block text-sm font-medium text-slate-700">
              Billing Address
            </label>
            <textarea
              id="v-address"
              rows={2}
              {...register('address')}
              className="mt-1.5 block w-full rounded-lg border border-slate-300 px-3 py-2 text-sm"
            />
          </div>
        </div>

        <div className="mt-6 flex justify-end gap-3 border-t border-slate-100 pt-4">
          <Link
            to={basePath}
            className="rounded-lg border border-slate-300 bg-white px-4 py-2 text-sm font-medium text-slate-700 hover:bg-slate-50"
          >
            Cancel
          </Link>
          <button
            type="submit"
            disabled={mutation.isPending}
            className="rounded-lg bg-indigo-600 px-4 py-2 text-sm font-medium text-white hover:bg-indigo-700 disabled:opacity-60"
          >
            {mutation.isPending ? 'Saving...' : isEdit ? 'Save Changes' : 'Create Vendor'}
          </button>
        </div>
      </form>
    </div>
  );
}
