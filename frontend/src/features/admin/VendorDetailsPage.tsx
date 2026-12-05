import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { AlertCircle, ArrowLeft, Ban, CheckCircle2, Pencil, RotateCcw } from 'lucide-react';
import { useState } from 'react';
import { Link, useLocation, useParams } from 'react-router-dom';
import { DashboardErrorState, DashboardLoadingState } from '../../components/common/StatePanels';
import { useAuth } from '../../hooks/useAuth';
import { formatDateTime } from '../../lib/format';
import { adminService } from '../../services/adminService';
import { ApiError } from '../../services/apiClient';

export function VendorDetailsPage() {
  const { vendorId } = useParams<{ vendorId: string }>();
  const location = useLocation();
  const { user } = useAuth();
  const isAuditor = user?.role === 'AUDITOR';
  const basePath = isAuditor
    ? '/auditor/vendors'
    : location.pathname.startsWith('/finance')
      ? '/finance/vendors'
      : '/admin/vendors';
  const queryClient = useQueryClient();

  const initialNotice = (location.state as { notice?: string } | null)?.notice ?? null;
  const [notice, setNotice] = useState<string | null>(initialNotice);
  const [confirmDeactivate, setConfirmDeactivate] = useState(false);
  const [confirmReactivate, setConfirmReactivate] = useState(false);

  const vendorQuery = useQuery({
    queryKey: ['admin', 'vendors', 'detail', vendorId],
    queryFn: () => adminService.getVendor(vendorId!),
    enabled: Boolean(vendorId),
  });

  const deactivateMutation = useMutation({
    mutationFn: () => adminService.deactivateVendor(vendorId!),
    onMutate: () => {
      setNotice(null);
      reactivateMutation.reset();
    },
    onSuccess: (updated) => {
      setConfirmDeactivate(false);
      setNotice(`Vendor ${updated.companyName} deactivated.`);
      queryClient.setQueryData(['admin', 'vendors', 'detail', vendorId], updated);
      queryClient.invalidateQueries({ queryKey: ['admin', 'vendors'] });
      queryClient.invalidateQueries({ queryKey: ['finance', 'vendors'] });
      queryClient.invalidateQueries({ queryKey: ['dashboard', 'admin'] });
      queryClient.invalidateQueries({ queryKey: ['dashboard', 'finance'] });
    },
  });

  const reactivateMutation = useMutation({
    mutationFn: () => adminService.reactivateVendor(vendorId!),
    onMutate: () => {
      setNotice(null);
      deactivateMutation.reset();
    },
    onSuccess: (updated) => {
      setConfirmReactivate(false);
      setNotice(`Vendor ${updated.companyName} reactivated.`);
      queryClient.setQueryData(['admin', 'vendors', 'detail', vendorId], updated);
      queryClient.invalidateQueries({ queryKey: ['admin', 'vendors'] });
      queryClient.invalidateQueries({ queryKey: ['finance', 'vendors'] });
      queryClient.invalidateQueries({ queryKey: ['dashboard', 'admin'] });
      queryClient.invalidateQueries({ queryKey: ['dashboard', 'finance'] });
    },
  });

  const actionError = deactivateMutation.error ?? reactivateMutation.error;

  return (
    <div className="space-y-6">
      <Link
        to={basePath}
        className="inline-flex items-center gap-1 text-xs font-medium text-slate-600 hover:text-slate-900"
      >
        <ArrowLeft className="h-3.5 w-3.5" aria-hidden="true" />
        Back to vendors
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
          <span>
            {actionError instanceof ApiError
              ? actionError.message
              : 'Unable to update vendor status.'}
          </span>
        </div>
      )}

      {vendorQuery.isLoading && <DashboardLoadingState label="Loading vendor..." />}

      {vendorQuery.isError && (
        <DashboardErrorState
          title="Unable to load vendor"
          message={vendorQuery.error instanceof ApiError ? vendorQuery.error.message : 'Failed to load vendor.'}
          onRetry={() => vendorQuery.refetch()}
        />
      )}

      {vendorQuery.data && (
        <section className="rounded-xl border border-slate-200 bg-white p-6 shadow-xs">
          <div className="flex flex-col gap-4 sm:flex-row sm:items-start sm:justify-between">
            <div>
              <div className="flex flex-wrap items-center gap-3">
                <h1 className="text-xl font-semibold text-slate-900">{vendorQuery.data.companyName}</h1>
                <span
                  className={`inline-flex items-center rounded-md px-2 py-0.5 text-xs font-medium ring-1 ring-inset ${
                    vendorQuery.data.isActive
                      ? 'bg-emerald-50 text-emerald-700 ring-emerald-600/20'
                      : 'bg-slate-100 text-slate-600 ring-slate-500/20'
                  }`}
                >
                  {vendorQuery.data.isActive ? 'Active' : 'Inactive'}
                </span>
              </div>
              <p className="mt-1 text-sm text-slate-600">{vendorQuery.data.email}</p>
            </div>

            {!isAuditor && (
              <div className="flex items-center gap-2">
                <Link
                  to={`${basePath}/${vendorQuery.data.id}/edit`}
                  className="inline-flex items-center gap-1.5 rounded-lg border border-slate-300 bg-white px-3 py-1.5 text-xs font-medium text-slate-700 hover:bg-slate-50"
                >
                  <Pencil className="h-3.5 w-3.5" aria-hidden="true" />
                  Edit Vendor
                </Link>
                {vendorQuery.data.isActive ? (
                  <button
                    type="button"
                    onClick={() => setConfirmDeactivate(true)}
                    className="inline-flex items-center gap-1.5 rounded-lg border border-red-300 bg-white px-3 py-1.5 text-xs font-medium text-red-700 hover:bg-red-50"
                  >
                    <Ban className="h-3.5 w-3.5" aria-hidden="true" />
                    Deactivate
                  </button>
                ) : (
                  <button
                    type="button"
                    onClick={() => setConfirmReactivate(true)}
                    className="inline-flex items-center gap-1.5 rounded-lg border border-emerald-300 bg-emerald-50 px-3 py-1.5 text-xs font-medium text-emerald-800 hover:bg-emerald-100"
                  >
                    <RotateCcw className="h-3.5 w-3.5" aria-hidden="true" />
                    Reactivate
                  </button>
                )}
              </div>
            )}
          </div>

          <dl className="mt-6 grid grid-cols-1 gap-4 border-t border-slate-100 pt-5 text-sm sm:grid-cols-2 lg:grid-cols-3">
            <div>
              <dt className="text-xs font-medium text-slate-500">Contact Person</dt>
              <dd className="mt-1 text-slate-800">{vendorQuery.data.contactPerson || '—'}</dd>
            </div>
            <div>
              <dt className="text-xs font-medium text-slate-500">Phone</dt>
              <dd className="mt-1 text-slate-800">{vendorQuery.data.phone || '—'}</dd>
            </div>
            <div>
              <dt className="text-xs font-medium text-slate-500">GSTIN</dt>
              <dd className="mt-1 font-mono text-xs text-slate-800">{vendorQuery.data.gstin || '—'}</dd>
            </div>
            <div>
              <dt className="text-xs font-medium text-slate-500">Location</dt>
              <dd className="mt-1 text-slate-800">
                {[vendorQuery.data.city, vendorQuery.data.state, vendorQuery.data.pincode]
                  .filter(Boolean)
                  .join(', ') || '—'}
              </dd>
            </div>
            <div>
              <dt className="text-xs font-medium text-slate-500">Address</dt>
              <dd className="mt-1 text-slate-800">{vendorQuery.data.address || '—'}</dd>
            </div>
            <div>
              <dt className="text-xs font-medium text-slate-500">Created At</dt>
              <dd className="mt-1 text-xs text-slate-600">{formatDateTime(vendorQuery.data.createdAt)}</dd>
            </div>
          </dl>
        </section>
      )}

      {confirmDeactivate && vendorQuery.data && (
        <div
          className="fixed inset-0 z-50 flex items-center justify-center bg-slate-900/40 p-4"
          role="dialog"
          aria-modal="true"
          aria-labelledby="vendor-deactivate-modal-title"
          onKeyDown={(e) => {
            if (e.key === 'Escape' && !deactivateMutation.isPending) setConfirmDeactivate(false);
          }}
        >
          <div className="w-full max-w-md rounded-xl border border-slate-200 bg-white p-6 shadow-lg">
            <h2 id="vendor-deactivate-modal-title" className="text-base font-semibold text-slate-900">
              Deactivate Vendor
            </h2>
            <p className="mt-2 text-sm text-slate-600">
              Deactivate <span className="font-medium text-slate-900">{vendorQuery.data.companyName}</span>? New
              purchase requests and POs will no longer accept this vendor.
            </p>
            {deactivateMutation.error && (
              <div role="alert" className="mt-3 rounded-lg border border-red-200 bg-red-50 p-3 text-xs text-red-700">
                {deactivateMutation.error instanceof ApiError ? deactivateMutation.error.message : 'Unable to deactivate vendor.'}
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

      {confirmReactivate && vendorQuery.data && (
        <div
          className="fixed inset-0 z-50 flex items-center justify-center bg-slate-900/40 p-4"
          role="dialog"
          aria-modal="true"
          aria-labelledby="vendor-reactivate-modal-title"
          onKeyDown={(e) => {
            if (e.key === 'Escape' && !reactivateMutation.isPending) setConfirmReactivate(false);
          }}
        >
          <div className="w-full max-w-md rounded-xl border border-slate-200 bg-white p-6 shadow-lg">
            <h2 id="vendor-reactivate-modal-title" className="text-base font-semibold text-slate-900">
              Reactivate Vendor
            </h2>
            <p className="mt-2 text-sm text-slate-600">
              Reactivate <span className="font-medium text-slate-900">{vendorQuery.data.companyName}</span>? They will
              become selectable again for new purchase requests and purchase orders.
            </p>
            {reactivateMutation.error && (
              <div role="alert" className="mt-3 rounded-lg border border-red-200 bg-red-50 p-3 text-xs text-red-700">
                {reactivateMutation.error instanceof ApiError ? reactivateMutation.error.message : 'Unable to reactivate vendor.'}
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
