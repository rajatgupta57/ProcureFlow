import { zodResolver } from '@hookform/resolvers/zod';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { AlertCircle, ArrowLeft, Info } from 'lucide-react';
import { useCallback, useEffect, useMemo } from 'react';
import { useFieldArray, useForm } from 'react-hook-form';
import { Link, useNavigate, useSearchParams } from 'react-router-dom';
import { z } from 'zod';
import { EmptyState } from '../../components/common/StatePanels';
import { formatCurrencyInr } from '../../lib/format';
import { ApiError } from '../../services/apiClient';
import { financeService } from '../../services/financeService';
import type { PurchaseRequestResponse } from '../../types/purchaseRequest';

const todayIso = () => new Date().toISOString().slice(0, 10);

const poItemSchema = z.object({
  purchaseRequestItemId: z.string().trim().uuid('Valid request item UUID is required'),
  unitPrice: z.coerce.number().min(0, 'Unit price cannot be negative'),
  taxRate: z.coerce.number().min(0, 'Tax rate cannot be negative').max(100, 'Max 100%'),
});

const createPoSchema = z.object({
  purchaseRequestId: z.string().trim().uuid('Select an approved purchase request'),
  vendorId: z.string().trim().uuid('Select an active vendor'),
  orderDate: z.string().min(1, 'Order date is required'),
  replacesPurchaseOrderId: z.string().optional(),
  items: z.array(poItemSchema).min(1, 'At least one item is required'),
});

type CreatePoValues = z.infer<typeof createPoSchema>;

export function CreatePurchaseOrderPage() {
  const navigate = useNavigate();
  const [searchParams] = useSearchParams();
  const queryClient = useQueryClient();
  const initialPrId = searchParams.get('purchaseRequestId') ?? '';
  const initialReplacesPoId = searchParams.get('replacesPoId') ?? '';

  const vendorsQuery = useQuery({
    queryKey: ['finance', 'vendors'],
    queryFn: () => financeService.listVendors(),
  });

  const approvedRequestsQuery = useQuery({
    queryKey: ['finance', 'approved-purchase-requests'],
    queryFn: () =>
      financeService.listPurchaseRequests({
        status: 'APPROVED',
        unconvertedOnly: true,
        page: 0,
        size: 100,
      }),
  });

  const {
    register,
    control,
    handleSubmit,
    setValue,
    watch,
    formState: { errors },
  } = useForm<CreatePoValues>({
    resolver: zodResolver(createPoSchema),
    defaultValues: {
      purchaseRequestId: '',
      vendorId: '',
      orderDate: todayIso(),
      replacesPurchaseOrderId: '',
      items: [],
    },
  });

  const { fields, replace } = useFieldArray({ control, name: 'items' });
  const selectedPrId = watch('purchaseRequestId');
  const selectedReplacesPoId = watch('replacesPurchaseOrderId') ?? '';

  const priorPosQuery = useQuery({
    queryKey: ['finance', 'purchase-orders', 'by-request', selectedPrId],
    queryFn: () =>
      financeService.listPurchaseOrders({
        purchaseRequestId: selectedPrId,
        page: 0,
        size: 20,
      }),
    enabled: Boolean(selectedPrId),
  });

  const priorPos = useMemo(() => priorPosQuery.data?.content ?? [], [priorPosQuery.data]);
  const activeExistingPo = useMemo(
    () => priorPos.find((po) => po.status !== 'CANCELLED') ?? null,
    [priorPos],
  );
  const replaceableCancelledPos = useMemo(
    () => priorPos.filter((po) => po.status === 'CANCELLED' && !po.replacedByPurchaseOrderId),
    [priorPos],
  );
  const alreadyReplacedCancelledPos = useMemo(
    () => priorPos.filter((po) => po.status === 'CANCELLED' && Boolean(po.replacedByPurchaseOrderId)),
    [priorPos],
  );

  const vendorNameById = useMemo(() => {
    const map = new Map<string, string>();
    vendorsQuery.data?.forEach((v) => map.set(v.id, v.companyName));
    return map;
  }, [vendorsQuery.data]);

  const approvedRequests = useMemo(
    () => approvedRequestsQuery.data?.content ?? [],
    [approvedRequestsQuery.data],
  );

  const selectedPr: PurchaseRequestResponse | null = useMemo(
    () => approvedRequests.find((pr) => pr.id === selectedPrId) ?? null,
    [approvedRequests, selectedPrId],
  );

  const handleSelectPurchaseRequest = useCallback(
    (prId: string, preferredReplacesPoId?: string) => {
      setValue('purchaseRequestId', prId, { shouldValidate: true });
      setValue('replacesPurchaseOrderId', preferredReplacesPoId ?? '', { shouldValidate: false });
      const pr = approvedRequests.find((item) => item.id === prId);
      if (!pr) {
        setValue('vendorId', '', { shouldValidate: false });
        replace([]);
        return;
      }
      setValue('vendorId', pr.vendorId, { shouldValidate: true });
      replace(
        pr.items.map((item) => ({
          purchaseRequestItemId: item.id,
          unitPrice: item.estimatedUnitPrice,
          taxRate: 18,
        })),
      );
    },
    [approvedRequests, replace, setValue],
  );

  useEffect(() => {
    if (initialPrId && !selectedPrId && approvedRequests.some((pr) => pr.id === initialPrId)) {
      handleSelectPurchaseRequest(initialPrId, initialReplacesPoId);
    }
  }, [initialPrId, initialReplacesPoId, selectedPrId, approvedRequests, handleSelectPurchaseRequest]);

  useEffect(() => {
    if (replaceableCancelledPos.length > 0 && !selectedReplacesPoId) {
      const preferred = replaceableCancelledPos.find((po) => po.id === initialReplacesPoId)
        ?? replaceableCancelledPos[0];
      setValue('replacesPurchaseOrderId', preferred.id, { shouldValidate: false });
    }
  }, [replaceableCancelledPos, selectedReplacesPoId, initialReplacesPoId, setValue]);

  const mutation = useMutation({
    mutationFn: (values: CreatePoValues) =>
      financeService.createPurchaseOrder({
        purchaseRequestId: values.purchaseRequestId.trim(),
        vendorId: values.vendorId.trim(),
        orderDate: values.orderDate,
        replacesPurchaseOrderId: values.replacesPurchaseOrderId?.trim() || undefined,
        items: values.items.map((item) => ({
          purchaseRequestItemId: item.purchaseRequestItemId.trim(),
          unitPrice: item.unitPrice,
          taxRate: item.taxRate,
        })),
      }),
    onSuccess: (created) => {
      queryClient.invalidateQueries({ queryKey: ['finance', 'purchase-orders'] });
      queryClient.invalidateQueries({ queryKey: ['finance', 'approved-purchase-requests'] });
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
          Select an approved purchase request to populate contracted vendor and line items.
        </p>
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
                Approved Purchase Request
              </label>
              <select
                id="po-pr-id"
                disabled={approvedRequestsQuery.isLoading}
                value={selectedPrId}
                onChange={(e) => handleSelectPurchaseRequest(e.target.value)}
                className="mt-1.5 block w-full rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm text-slate-900 focus:border-indigo-600 focus:outline-none disabled:bg-slate-50"
              >
                <option value="">
                  {approvedRequestsQuery.isLoading
                    ? 'Loading approved requests...'
                    : 'Select an approved request...'}
                </option>
                {approvedRequests.map((pr) => {
                  const vendorLabel = vendorNameById.get(pr.vendorId);
                  return (
                    <option key={pr.id} value={pr.id}>
                      {pr.requestNumber} — {pr.title}
                      {vendorLabel ? ` (${vendorLabel})` : ''} — {formatCurrencyInr(pr.estimatedAmount)}
                    </option>
                  );
                })}
              </select>
              {approvedRequestsQuery.isError && (
                <div role="alert" className="mt-1.5 flex items-center justify-between gap-2 text-xs text-red-600">
                  <span>
                    {approvedRequestsQuery.error instanceof ApiError
                      ? approvedRequestsQuery.error.message
                      : 'Unable to load approved purchase requests.'}
                  </span>
                  <button
                    type="button"
                    onClick={() => approvedRequestsQuery.refetch()}
                    className="rounded border border-red-300 bg-white px-2 py-0.5 font-medium text-red-700 hover:bg-red-50"
                  >
                    Retry
                  </button>
                </div>
              )}
              {approvedRequestsQuery.isSuccess && approvedRequests.length === 0 && (
                <p className="mt-1 text-xs text-amber-700">
                  No approved, unconverted purchase requests available.
                </p>
              )}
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

          {selectedPrId && priorPosQuery.isLoading && (
            <p className="mt-4 text-xs text-slate-500">Checking existing purchase orders for this request...</p>
          )}

          {activeExistingPo && (
            <div
              role="alert"
              className="mt-4 flex items-start gap-2 rounded-lg border border-amber-200 bg-amber-50 p-3 text-xs text-amber-900"
            >
              <AlertCircle className="mt-0.5 h-4 w-4 shrink-0 text-amber-700" aria-hidden="true" />
              <span>
                Replacement unavailable: active purchase order{' '}
                <span className="font-mono font-semibold">{activeExistingPo.poNumber}</span> (
                {activeExistingPo.status}) already exists for this request. Cancel it before creating a replacement.
              </span>
            </div>
          )}

          {!activeExistingPo && replaceableCancelledPos.length > 0 && (
            <div className="mt-4 rounded-lg border border-indigo-200 bg-indigo-50/60 p-4">
              <div className="flex items-start gap-2 text-xs text-indigo-900">
                <Info className="mt-0.5 h-4 w-4 shrink-0 text-indigo-600" aria-hidden="true" />
                <div className="flex-1">
                  <p className="font-medium">Replacement Purchase Order</p>
                  <p className="mt-0.5 text-indigo-800">
                    This request has a cancelled purchase order. Select which cancelled PO this new order replaces.
                  </p>
                  <label htmlFor="po-replaces-id" className="mt-2 block text-xs font-medium text-indigo-950">
                    Replaces Cancelled PO
                  </label>
                  <select
                    id="po-replaces-id"
                    {...register('replacesPurchaseOrderId')}
                    className="mt-1 block w-full max-w-md rounded-lg border border-indigo-300 bg-white px-3 py-1.5 text-xs text-slate-900 focus:border-indigo-600 focus:outline-none"
                  >
                    {replaceableCancelledPos.map((po) => (
                      <option key={po.id} value={po.id}>
                        {po.poNumber} (Cancelled · {po.orderDate} · {formatCurrencyInr(po.totalAmount)})
                      </option>
                    ))}
                  </select>
                </div>
              </div>
            </div>
          )}

          {!activeExistingPo && replaceableCancelledPos.length === 0 && alreadyReplacedCancelledPos.length > 0 && (
            <p className="mt-4 text-xs text-slate-600">
              Prior cancelled PO ({alreadyReplacedCancelledPos[0].poNumber}) has already been replaced by{' '}
              <span className="font-mono font-medium">
                {alreadyReplacedCancelledPos[0].replacedByPoNumber}
              </span>
              .
            </p>
          )}
        </section>

        <section className="rounded-xl border border-slate-200 bg-white p-6 shadow-xs">
          <div className="flex items-center justify-between">
            <h2 className="text-sm font-semibold text-slate-900">Contracted Line Items</h2>
            {selectedPr && (
              <span className="text-xs text-slate-500">
                Populated from {selectedPr.requestNumber} ({selectedPr.items.length} items)
              </span>
            )}
          </div>

          <div className="mt-4 space-y-3">
            {fields.length === 0 ? (
              <EmptyState
                title="No purchase request selected"
                description="Choose an approved purchase request above to load its line items."
              />
            ) : (
              fields.map((field, index) => {
                const sourceItem = selectedPr?.items[index];
                return (
                  <div
                    key={field.id}
                    className="grid grid-cols-1 gap-3 rounded-lg border border-slate-200 bg-slate-50/50 p-4 sm:grid-cols-12"
                  >
                    <input type="hidden" {...register(`items.${index}.purchaseRequestItemId`)} />
                    <div className="sm:col-span-6">
                      <p className="text-xs font-medium text-slate-700">
                        {sourceItem?.itemName ?? `Line Item ${index + 1}`}
                      </p>
                      {sourceItem?.description && (
                        <p className="mt-0.5 text-xs text-slate-500">{sourceItem.description}</p>
                      )}
                      <p className="mt-1 text-xs text-slate-600">
                        Quantity: <span className="font-medium">{sourceItem?.quantity ?? '—'}</span>
                        {sourceItem && ` · Est. Unit Price: ${formatCurrencyInr(sourceItem.estimatedUnitPrice)}`}
                      </p>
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
                  </div>
                );
              })
            )}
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
