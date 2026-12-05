import { zodResolver } from '@hookform/resolvers/zod';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { AlertCircle, ArrowLeft, Plus, Trash2 } from 'lucide-react';
import { useEffect } from 'react';
import { useFieldArray, useForm } from 'react-hook-form';
import { Link, useNavigate, useParams } from 'react-router-dom';
import { z } from 'zod';
import { DashboardErrorState, DashboardLoadingState } from '../../components/common/StatePanels';
import { useAuth } from '../../hooks/useAuth';
import { formatCurrencyInr, localTodayIso } from '../../lib/format';
import { ApiError } from '../../services/apiClient';
import { purchaseRequestService } from '../../services/purchaseRequestService';

const itemSchema = z.object({
  itemName: z.string().trim().min(1, 'Item name is required').max(150, 'Max 150 characters'),
  description: z.string().max(2000, 'Max 2000 characters').optional(),
  quantity: z.coerce.number().min(0.01, 'Quantity must be at least 0.01'),
  estimatedUnitPrice: z.coerce.number().min(0, 'Unit price cannot be negative'),
});

const buildRequestSchema = (allowPastDate: boolean) =>
  z.object({
    title: z.string().trim().min(1, 'Title is required').max(150, 'Max 150 characters'),
    description: z.string().trim().min(1, 'Business justification is required').max(4000, 'Max 4000 characters'),
    requiredDate: z
      .string()
      .min(1, 'Required date is required')
      .refine((val) => allowPastDate || val >= localTodayIso(), 'Required date must be today or in the future'),
    vendorId: z.string().trim().uuid('Select an active vendor'),
    items: z.array(itemSchema).min(1, 'At least one line item is required').max(100, 'Maximum 100 items allowed'),
  });

type CreateRequestFormValues = z.infer<ReturnType<typeof buildRequestSchema>>;

export function CreatePurchaseRequestPage() {
  const { requestId } = useParams<{ requestId: string }>();
  const isEdit = Boolean(requestId);
  const { user } = useAuth();
  const navigate = useNavigate();
  const queryClient = useQueryClient();

  const existingQuery = useQuery({
    queryKey: ['purchase-requests', 'detail', user?.id, requestId],
    queryFn: () => purchaseRequestService.getById(user!.id, requestId!),
    enabled: Boolean(isEdit && user?.id && requestId),
  });

  const vendorsQuery = useQuery({
    queryKey: ['employee', 'active-vendors'],
    queryFn: () => purchaseRequestService.listActiveVendors(),
  });

  const {
    register,
    control,
    handleSubmit,
    reset,
    watch,
    formState: { errors },
  } = useForm<CreateRequestFormValues>({
    resolver: zodResolver(buildRequestSchema(isEdit)),
    defaultValues: {
      title: '',
      description: '',
      requiredDate: localTodayIso(),
      vendorId: '',
      items: [{ itemName: '', description: '', quantity: 1, estimatedUnitPrice: 0 }],
    },
  });

  useEffect(() => {
    if (isEdit && existingQuery.data) {
      reset({
        title: existingQuery.data.title,
        description: existingQuery.data.description,
        requiredDate: existingQuery.data.requiredDate,
        vendorId: existingQuery.data.vendorId,
        items: existingQuery.data.items.map((item) => ({
          itemName: item.itemName,
          description: item.description ?? '',
          quantity: item.quantity,
          estimatedUnitPrice: item.estimatedUnitPrice,
        })),
      });
    }
  }, [isEdit, existingQuery.data, reset]);

  const { fields, append, remove } = useFieldArray({ control, name: 'items' });
  const watchedItems = watch('items');
  const estimatedTotal = watchedItems.reduce((sum, item) => {
    const qty = Number(item.quantity) || 0;
    const price = Number(item.estimatedUnitPrice) || 0;
    return sum + qty * price;
  }, 0);

  const mutation = useMutation({
    mutationFn: (values: CreateRequestFormValues) => {
      const payload = {
        title: values.title.trim(),
        description: values.description.trim(),
        requiredDate: values.requiredDate,
        vendorId: values.vendorId.trim(),
        items: values.items.map((item) => ({
          itemName: item.itemName.trim(),
          description: item.description?.trim() ? item.description.trim() : undefined,
          quantity: item.quantity,
          estimatedUnitPrice: item.estimatedUnitPrice,
        })),
      };
      return isEdit
        ? purchaseRequestService.update(user!.id, requestId!, payload)
        : purchaseRequestService.create(user!.id, payload);
    },
    onSuccess: (saved) => {
      queryClient.invalidateQueries({ queryKey: ['purchase-requests'] });
      queryClient.invalidateQueries({ queryKey: ['dashboard', 'employee'] });
      navigate(`/employee/purchase-requests/${saved.id}`, {
        replace: true,
        state: {
          createdMessage: isEdit
            ? `Purchase request ${saved.requestNumber} updated.`
            : `Purchase request ${saved.requestNumber} submitted for approval.`,
        },
      });
    },
  });

  if (isEdit && existingQuery.isLoading) {
    return <DashboardLoadingState label="Loading purchase request..." />;
  }

  if (isEdit && existingQuery.isError) {
    return (
      <DashboardErrorState
        title="Unable to load purchase request"
        message={
          existingQuery.error instanceof ApiError
            ? existingQuery.error.message
            : 'Failed to load purchase request.'
        }
        onRetry={() => existingQuery.refetch()}
      />
    );
  }

  if (isEdit && existingQuery.data && existingQuery.data.status !== 'PENDING_APPROVAL') {
    return (
      <div className="space-y-4">
        <Link
          to={`/employee/purchase-requests/${requestId}`}
          className="inline-flex items-center gap-1 text-xs font-medium text-slate-600 hover:text-slate-900"
        >
          <ArrowLeft className="h-3.5 w-3.5" aria-hidden="true" />
          Back to request details
        </Link>
        <div role="alert" className="rounded-xl border border-amber-200 bg-amber-50 p-5 text-sm text-amber-900">
          Only requests in <strong>PENDING_APPROVAL</strong> status can be edited. This request is currently{' '}
          <strong>{existingQuery.data.status}</strong>.
        </div>
      </div>
    );
  }

  return (
    <div className="space-y-6">
      <div className="flex items-center justify-between">
        <div>
          <Link
            to={isEdit ? `/employee/purchase-requests/${requestId}` : '/employee/purchase-requests'}
            className="inline-flex items-center gap-1 text-xs font-medium text-slate-600 hover:text-slate-900"
          >
            <ArrowLeft className="h-3.5 w-3.5" aria-hidden="true" />
            {isEdit ? 'Back to request details' : 'Back to purchase requests'}
          </Link>
          <h1 className="mt-2 text-xl font-semibold text-slate-900">
            {isEdit ? `Edit Purchase Request ${existingQuery.data?.requestNumber ?? ''}` : 'New Purchase Request'}
          </h1>
          <p className="mt-1 text-sm text-slate-600">
            {isEdit
              ? 'Update details and line items while your request is pending approval.'
              : 'Submit a requisition for review by your assigned manager.'}
          </p>
        </div>
      </div>

      <form onSubmit={handleSubmit((values) => mutation.mutate(values))} noValidate className="space-y-6">
        {mutation.isError && (
          <div
            role="alert"
            className="flex items-start gap-2.5 rounded-xl border border-red-200 bg-red-50 p-4 text-sm text-red-700"
          >
            <AlertCircle className="mt-0.5 h-4 w-4 shrink-0" aria-hidden="true" />
            <span>
              {mutation.error instanceof ApiError
                ? mutation.error.message
                : 'Unable to submit purchase request.'}
            </span>
          </div>
        )}

        <section className="rounded-xl border border-slate-200 bg-white p-6 shadow-xs">
          <h2 className="text-sm font-semibold text-slate-900">Request Details</h2>
          <div className="mt-4 grid grid-cols-1 gap-4 sm:grid-cols-2">
            <div className="sm:col-span-2">
              <label htmlFor="pr-title" className="block text-sm font-medium text-slate-700">
                Title
              </label>
              <input
                id="pr-title"
                type="text"
                placeholder="e.g., Engineering Team Monitors"
                {...register('title')}
                className="mt-1.5 block w-full rounded-lg border border-slate-300 px-3 py-2 text-sm text-slate-900 focus:border-indigo-600 focus:ring-2 focus:ring-indigo-600/20 focus:outline-none"
              />
              {errors.title && <p className="mt-1 text-xs text-red-600">{errors.title.message}</p>}
            </div>

            <div>
              <label htmlFor="pr-vendor" className="block text-sm font-medium text-slate-700">
                Preferred Vendor
              </label>
              <select
                id="pr-vendor"
                disabled={vendorsQuery.isLoading}
                {...register('vendorId')}
                className="mt-1.5 block w-full rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm text-slate-900 focus:border-indigo-600 focus:ring-2 focus:ring-indigo-600/20 focus:outline-none disabled:bg-slate-50"
              >
                <option value="">
                  {vendorsQuery.isLoading ? 'Loading active vendors...' : 'Select an active vendor...'}
                </option>
                {vendorsQuery.data?.map((vendor) => {
                  const location = [vendor.city, vendor.state].filter(Boolean).join(', ');
                  return (
                    <option key={vendor.id} value={vendor.id}>
                      {location ? `${vendor.companyName} (${location})` : vendor.companyName}
                    </option>
                  );
                })}
              </select>
              {vendorsQuery.isError && (
                <div role="alert" className="mt-1.5 flex items-center justify-between gap-2 text-xs text-red-600">
                  <span>
                    {vendorsQuery.error instanceof ApiError
                      ? vendorsQuery.error.message
                      : 'Unable to load active vendors.'}
                  </span>
                  <button
                    type="button"
                    onClick={() => vendorsQuery.refetch()}
                    className="rounded border border-red-300 bg-white px-2 py-0.5 font-medium text-red-700 hover:bg-red-50"
                  >
                    Retry
                  </button>
                </div>
              )}
              {vendorsQuery.isSuccess && vendorsQuery.data.length === 0 && (
                <p className="mt-1 text-xs text-amber-700">
                  No active vendors available. Contact Finance or Admin to add a vendor.
                </p>
              )}
              {errors.vendorId && <p className="mt-1 text-xs text-red-600">{errors.vendorId.message}</p>}
            </div>

            <div>
              <label htmlFor="pr-required-date" className="block text-sm font-medium text-slate-700">
                Required By Date
              </label>
              <input
                id="pr-required-date"
                type="date"
                {...register('requiredDate')}
                className="mt-1.5 block w-full rounded-lg border border-slate-300 px-3 py-2 text-sm text-slate-900 focus:border-indigo-600 focus:ring-2 focus:ring-indigo-600/20 focus:outline-none"
              />
              {errors.requiredDate && (
                <p className="mt-1 text-xs text-red-600">{errors.requiredDate.message}</p>
              )}
            </div>

            <div className="sm:col-span-2">
              <label htmlFor="pr-description" className="block text-sm font-medium text-slate-700">
                Business Justification
              </label>
              <textarea
                id="pr-description"
                rows={3}
                placeholder="Explain the business need for this purchase..."
                {...register('description')}
                className="mt-1.5 block w-full rounded-lg border border-slate-300 px-3 py-2 text-sm text-slate-900 focus:border-indigo-600 focus:ring-2 focus:ring-indigo-600/20 focus:outline-none"
              />
              {errors.description && (
                <p className="mt-1 text-xs text-red-600">{errors.description.message}</p>
              )}
            </div>
          </div>
        </section>

        <section className="rounded-xl border border-slate-200 bg-white p-6 shadow-xs">
          <div className="flex items-center justify-between">
            <h2 className="text-sm font-semibold text-slate-900">Line Items</h2>
            <button
              type="button"
              onClick={() => append({ itemName: '', description: '', quantity: 1, estimatedUnitPrice: 0 })}
              className="inline-flex items-center gap-1 rounded-lg border border-slate-300 bg-white px-3 py-1.5 text-xs font-medium text-slate-700 hover:bg-slate-50"
            >
              <Plus className="h-3.5 w-3.5" aria-hidden="true" />
              Add Item
            </button>
          </div>

          <div className="mt-4 space-y-4">
            {fields.map((field, index) => (
              <div
                key={field.id}
                className="rounded-lg border border-slate-200 bg-slate-50/50 p-4"
              >
                <div className="grid grid-cols-1 gap-3 sm:grid-cols-12">
                  <div className="sm:col-span-5">
                    <label
                      htmlFor={`item-name-${index}`}
                      className="block text-xs font-medium text-slate-700"
                    >
                      Item Name
                    </label>
                    <input
                      id={`item-name-${index}`}
                      type="text"
                      {...register(`items.${index}.itemName`)}
                      className="mt-1 block w-full rounded-lg border border-slate-300 bg-white px-3 py-1.5 text-sm text-slate-900 focus:border-indigo-600 focus:outline-none"
                    />
                    {errors.items?.[index]?.itemName && (
                      <p className="mt-1 text-xs text-red-600">
                        {errors.items[index]?.itemName?.message}
                      </p>
                    )}
                  </div>

                  <div className="sm:col-span-3">
                    <label
                      htmlFor={`item-qty-${index}`}
                      className="block text-xs font-medium text-slate-700"
                    >
                      Quantity
                    </label>
                    <input
                      id={`item-qty-${index}`}
                      type="number"
                      step="0.01"
                      min="0.01"
                      {...register(`items.${index}.quantity`)}
                      className="mt-1 block w-full rounded-lg border border-slate-300 bg-white px-3 py-1.5 text-sm text-slate-900 focus:border-indigo-600 focus:outline-none"
                    />
                    {errors.items?.[index]?.quantity && (
                      <p className="mt-1 text-xs text-red-600">
                        {errors.items[index]?.quantity?.message}
                      </p>
                    )}
                  </div>

                  <div className="sm:col-span-3">
                    <label
                      htmlFor={`item-price-${index}`}
                      className="block text-xs font-medium text-slate-700"
                    >
                      Estimated Unit Price (INR)
                    </label>
                    <input
                      id={`item-price-${index}`}
                      type="number"
                      step="0.01"
                      min="0"
                      {...register(`items.${index}.estimatedUnitPrice`)}
                      className="mt-1 block w-full rounded-lg border border-slate-300 bg-white px-3 py-1.5 text-sm text-slate-900 focus:border-indigo-600 focus:outline-none"
                    />
                    {errors.items?.[index]?.estimatedUnitPrice && (
                      <p className="mt-1 text-xs text-red-600">
                        {errors.items[index]?.estimatedUnitPrice?.message}
                      </p>
                    )}
                  </div>

                  <div className="flex items-end justify-end sm:col-span-1">
                    <button
                      type="button"
                      disabled={fields.length <= 1}
                      onClick={() => remove(index)}
                      aria-label={`Remove item ${index + 1}`}
                      className="rounded-lg p-2 text-slate-500 hover:bg-red-50 hover:text-red-600 disabled:cursor-not-allowed disabled:opacity-40"
                    >
                      <Trash2 className="h-4 w-4" aria-hidden="true" />
                    </button>
                  </div>

                  <div className="sm:col-span-12">
                    <label
                      htmlFor={`item-desc-${index}`}
                      className="block text-xs font-medium text-slate-700"
                    >
                      Specifications (optional)
                    </label>
                    <input
                      id={`item-desc-${index}`}
                      type="text"
                      {...register(`items.${index}.description`)}
                      className="mt-1 block w-full rounded-lg border border-slate-300 bg-white px-3 py-1.5 text-sm text-slate-900 focus:border-indigo-600 focus:outline-none"
                    />
                  </div>
                </div>
              </div>
            ))}
          </div>

          <div className="mt-5 flex flex-col items-end justify-between gap-4 border-t border-slate-200 pt-4 sm:flex-row sm:items-center">
            <div className="text-sm text-slate-700">
              Estimated Total:{' '}
              <span className="font-semibold text-slate-900">{formatCurrencyInr(estimatedTotal)}</span>
            </div>
            <div className="flex items-center gap-3">
              <Link
                to={isEdit ? `/employee/purchase-requests/${requestId}` : '/employee/purchase-requests'}
                className="rounded-lg border border-slate-300 bg-white px-4 py-2 text-sm font-medium text-slate-700 hover:bg-slate-50"
              >
                Cancel
              </Link>
              <button
                type="submit"
                disabled={mutation.isPending}
                className="rounded-lg bg-indigo-600 px-4 py-2 text-sm font-medium text-white hover:bg-indigo-700 disabled:cursor-not-allowed disabled:opacity-60"
              >
                {mutation.isPending
                  ? isEdit
                    ? 'Saving...'
                    : 'Submitting...'
                  : isEdit
                    ? 'Save Changes'
                    : 'Submit Request'}
              </button>
            </div>
          </div>
        </section>
      </form>
    </div>
  );
}
