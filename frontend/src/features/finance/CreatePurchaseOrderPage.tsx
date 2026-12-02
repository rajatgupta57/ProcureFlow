import { zodResolver } from '@hookform/resolvers/zod';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { AlertCircle, ArrowLeft, Info, Plus, Trash2 } from 'lucide-react';
import { useFieldArray, useForm } from 'react-hook-form';
import { Link, useNavigate } from 'react-router-dom';
import { z } from 'zod';
import { ApiError } from '../../services/apiClient';
import { financeService } from '../../services/financeService';

const todayIso = () => new Date().toISOString().slice(0, 10);

const poItemSchema = z.object({
  purchaseRequestItemId: z.string().trim().uuid('Enter a valid request item UUID'),
  unitPrice: z.coerce.number().min(0, 'Unit price cannot be negative'),
  taxRate: z.coerce.number().min(0, 'Tax rate cannot be negative').max(100, 'Max 100%'),
});

const createPoSchema = z.object({
  purchaseRequestId: z.string().trim().uuid('Enter a valid approved purchase request UUID'),
  vendorId: z.string().trim().uuid('Select an active vendor'),
  orderDate: z.string().min(1, 'Order date is required'),
  items: z.array(poItemSchema).min(1, 'At least one item is required'),
});

type CreatePoValues = z.infer<typeof createPoSchema>;

export function CreatePurchaseOrderPage() {
  const navigate = useNavigate();
  const queryClient = useQueryClient();

  const vendorsQuery = useQuery({
    queryKey: ['finance', 'vendors'],
    queryFn: () => financeService.listVendors(),
  });

  const {
    register,
    control,
    handleSubmit,
    formState: { errors },
  } = useForm<CreatePoValues>({
    resolver: zodResolver(createPoSchema),
    defaultValues: {
      purchaseRequestId: '',
      vendorId: '',
      orderDate: todayIso(),
      items: [{ purchaseRequestItemId: '', unitPrice: 0, taxRate: 18 }],
    },
  });

  const { fields, append, remove } = useFieldArray({ control, name: 'items' });

  const mutation = useMutation({
    mutationFn: (values: CreatePoValues) =>
      financeService.createPurchaseOrder({
        purchaseRequestId: values.purchaseRequestId.trim(),
        vendorId: values.vendorId.trim(),
        orderDate: values.orderDate,
        items: values.items.map((item) => ({
          purchaseRequestItemId: item.purchaseRequestItemId.trim(),
          unitPrice: item.unitPrice,
          taxRate: item.taxRate,
        })),
      }),
    onSuccess: (created) => {
      queryClient.invalidateQueries({ queryKey: ['finance', 'purchase-orders'] });
      queryClient.invalidateQueries({ queryKey: ['dashboard', 'finance'] });
      navigate(`/finance/purchase-orders/${created.id}`, {
        replace: true,
        state: { createdMessage: `Purchase order ${created.poNumber} created.` },
      });
    },
  });

  return (
    <div className="space-y-6">
      <div>
        <Link
          to="/finance/purchase-orders"
          className="inline-flex items-center gap-1 text-xs font-medium text-slate-600 hover:text-slate-900"
        >
          <ArrowLeft className="h-3.5 w-3.5" aria-hidden="true" />
          Back to purchase orders
        </Link>
        <h1 className="mt-2 text-xl font-semibold text-slate-900">Create Purchase Order</h1>
        <p className="mt-1 text-sm text-slate-600">
          Issue a formal purchase order against an approved purchase request.
        </p>
      </div>

      <div className="flex items-start gap-2.5 rounded-xl border border-indigo-200 bg-indigo-50 p-4 text-xs text-indigo-800">
        <Info className="mt-0.5 h-4 w-4 shrink-0" aria-hidden="true" />
        <span>
          Backend note: an organization-wide approved purchase requests listing endpoint for Finance is not yet exposed; enter the approved Purchase Request ID and its line item IDs directly.
        </span>
      </div>

      <form onSubmit={handleSubmit((values) => mutation.mutate(values))} noValidate className="space-y-6">
        {mutation.isError && (
          <div
            role="alert"
            className="flex items-start gap-2 rounded-xl border border-red-200 bg-red-50 p-4 text-sm text-red-700"
          >
            <AlertCircle className="mt-0.5 h-4 w-4 shrink-0" aria-hidden="true" />
            <span>{mutation.error instanceof ApiError ? mutation.error.message : 'Unable to create purchase order.'}</span>
          </div>
        )}

        <section className="rounded-xl border border-slate-200 bg-white p-6 shadow-xs">
          <h2 className="text-sm font-semibold text-slate-900">Order Details</h2>
          <div className="mt-4 grid grid-cols-1 gap-4 sm:grid-cols-3">
            <div>
              <label htmlFor="po-pr-id" className="block text-sm font-medium text-slate-700">
                Approved Purchase Request ID
              </label>
              <input
                id="po-pr-id"
                type="text"
                placeholder="UUID"
                {...register('purchaseRequestId')}
                className="mt-1.5 block w-full rounded-lg border border-slate-300 px-3 py-2 font-mono text-xs text-slate-900 focus:border-indigo-600 focus:outline-none"
              />
              {errors.purchaseRequestId && (
                <p className="mt-1 text-xs text-red-600">{errors.purchaseRequestId.message}</p>
              )}
            </div>

            <div>
              <label htmlFor="po-vendor-id" className="block text-sm font-medium text-slate-700">
                Vendor
              </label>
              <select
                id="po-vendor-id"
                {...register('vendorId')}
                className="mt-1.5 block w-full rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm text-slate-900 focus:border-indigo-600 focus:outline-none"
              >
                <option value="">Select vendor...</option>
                {vendorsQuery.data?.map((v) => (
                  <option key={v.id} value={v.id}>
                    {v.companyName}
                  </option>
                ))}
              </select>
              {errors.vendorId && <p className="mt-1 text-xs text-red-600">{errors.vendorId.message}</p>}
            </div>

            <div>
              <label htmlFor="po-order-date" className="block text-sm font-medium text-slate-700">
                Order Date
              </label>
              <input
                id="po-order-date"
                type="date"
                {...register('orderDate')}
                className="mt-1.5 block w-full rounded-lg border border-slate-300 px-3 py-2 text-sm text-slate-900 focus:border-indigo-600 focus:outline-none"
              />
              {errors.orderDate && <p className="mt-1 text-xs text-red-600">{errors.orderDate.message}</p>}
            </div>
          </div>
        </section>

        <section className="rounded-xl border border-slate-200 bg-white p-6 shadow-xs">
          <div className="flex items-center justify-between">
            <h2 className="text-sm font-semibold text-slate-900">Contracted Line Items</h2>
            <button
              type="button"
              onClick={() => append({ purchaseRequestItemId: '', unitPrice: 0, taxRate: 18 })}
              className="inline-flex items-center gap-1 rounded-lg border border-slate-300 bg-white px-3 py-1.5 text-xs font-medium text-slate-700 hover:bg-slate-50"
            >
              <Plus className="h-3.5 w-3.5" aria-hidden="true" />
              Add Item
            </button>
          </div>

          <div className="mt-4 space-y-3">
            {fields.map((field, index) => (
              <div
                key={field.id}
                className="grid grid-cols-1 gap-3 rounded-lg border border-slate-200 bg-slate-50/50 p-4 sm:grid-cols-12"
              >
                <div className="sm:col-span-5">
                  <label htmlFor={`po-item-id-${index}`} className="block text-xs font-medium text-slate-700">
                    Purchase Request Item ID
                  </label>
                  <input
                    id={`po-item-id-${index}`}
                    type="text"
                    placeholder="UUID"
                    {...register(`items.${index}.purchaseRequestItemId`)}
                    className="mt-1 block w-full rounded-lg border border-slate-300 bg-white px-3 py-1.5 font-mono text-xs text-slate-900 focus:border-indigo-600 focus:outline-none"
                  />
                  {errors.items?.[index]?.purchaseRequestItemId && (
                    <p className="mt-1 text-xs text-red-600">
                      {errors.items[index]?.purchaseRequestItemId?.message}
                    </p>
                  )}
                </div>

                <div className="sm:col-span-3">
                  <label htmlFor={`po-item-price-${index}`} className="block text-xs font-medium text-slate-700">
                    Agreed Unit Price (INR)
                  </label>
                  <input
                    id={`po-item-price-${index}`}
                    type="number"
                    step="0.01"
                    min="0"
                    {...register(`items.${index}.unitPrice`)}
                    className="mt-1 block w-full rounded-lg border border-slate-300 bg-white px-3 py-1.5 text-sm text-slate-900 focus:border-indigo-600 focus:outline-none"
                  />
                  {errors.items?.[index]?.unitPrice && (
                    <p className="mt-1 text-xs text-red-600">{errors.items[index]?.unitPrice?.message}</p>
                  )}
                </div>

                <div className="sm:col-span-3">
                  <label htmlFor={`po-item-tax-${index}`} className="block text-xs font-medium text-slate-700">
                    Tax Rate (%)
                  </label>
                  <input
                    id={`po-item-tax-${index}`}
                    type="number"
                    step="0.01"
                    min="0"
                    max="100"
                    {...register(`items.${index}.taxRate`)}
                    className="mt-1 block w-full rounded-lg border border-slate-300 bg-white px-3 py-1.5 text-sm text-slate-900 focus:border-indigo-600 focus:outline-none"
                  />
                  {errors.items?.[index]?.taxRate && (
                    <p className="mt-1 text-xs text-red-600">{errors.items[index]?.taxRate?.message}</p>
                  )}
                </div>

                <div className="flex items-end justify-end sm:col-span-1">
                  <button
                    type="button"
                    disabled={fields.length <= 1}
                    onClick={() => remove(index)}
                    aria-label={`Remove item ${index + 1}`}
                    className="rounded-lg p-2 text-slate-500 hover:bg-red-50 hover:text-red-600 disabled:opacity-40"
                  >
                    <Trash2 className="h-4 w-4" aria-hidden="true" />
                  </button>
                </div>
              </div>
            ))}
          </div>

          <div className="mt-5 flex justify-end gap-3 border-t border-slate-200 pt-4">
            <Link
              to="/finance/purchase-orders"
              className="rounded-lg border border-slate-300 bg-white px-4 py-2 text-sm font-medium text-slate-700 hover:bg-slate-50"
            >
              Cancel
            </Link>
            <button
              type="submit"
              disabled={mutation.isPending}
              className="rounded-lg bg-indigo-600 px-4 py-2 text-sm font-medium text-white hover:bg-indigo-700 disabled:opacity-60"
            >
              {mutation.isPending ? 'Creating...' : 'Create Purchase Order'}
            </button>
          </div>
        </section>
      </form>
    </div>
  );
}
