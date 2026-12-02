import { useQuery } from '@tanstack/react-query';
import { CheckCircle2, Plus, Search } from 'lucide-react';
import { useState } from 'react';
import { Link, useLocation } from 'react-router-dom';
import { DashboardErrorState, DashboardLoadingState, EmptyState } from '../../components/common/StatePanels';
import { adminService } from '../../services/adminService';
import { ApiError } from '../../services/apiClient';

export function VendorsListPage() {
  const location = useLocation();
  const notice = (location.state as { notice?: string } | null)?.notice ?? null;
  const [searchTerm, setSearchTerm] = useState('');

  const vendorsQuery = useQuery({
    queryKey: ['admin', 'vendors'],
    queryFn: () => adminService.listVendors(),
  });

  const filtered = (vendorsQuery.data ?? []).filter((v) => {
    const q = searchTerm.trim().toLowerCase();
    if (!q) return true;
    return (
      v.companyName.toLowerCase().includes(q) ||
      v.email.toLowerCase().includes(q) ||
      (v.gstin ?? '').toLowerCase().includes(q)
    );
  });

  return (
    <div className="space-y-6">
      <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
        <div>
          <h1 className="text-xl font-semibold text-slate-900">Vendors</h1>
          <p className="mt-1 text-sm text-slate-600">
            Manage active supplier master records, contact details, and tax identifiers.
          </p>
        </div>
        <Link
          to="/admin/vendors/new"
          className="inline-flex items-center justify-center gap-1.5 rounded-lg bg-indigo-600 px-4 py-2 text-sm font-medium text-white hover:bg-indigo-700"
        >
          <Plus className="h-4 w-4" aria-hidden="true" />
          New Vendor
        </Link>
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

      <div className="rounded-xl border border-slate-200 bg-white p-4 shadow-xs">
        <label htmlFor="vendor-search" className="sr-only">
          Search vendors
        </label>
        <div className="relative max-w-sm">
          <Search className="pointer-events-none absolute top-1/2 left-3 h-4 w-4 -translate-y-1/2 text-slate-400" />
          <input
            id="vendor-search"
            type="text"
            placeholder="Search by company, email, or GSTIN..."
            value={searchTerm}
            onChange={(e) => setSearchTerm(e.target.value)}
            className="block w-full rounded-lg border border-slate-300 py-1.5 pr-3 pl-9 text-sm text-slate-900 focus:border-indigo-600 focus:outline-none"
          />
        </div>
      </div>

      {vendorsQuery.isLoading && <DashboardLoadingState label="Loading vendors..." />}

      {vendorsQuery.isError && (
        <DashboardErrorState
          title="Unable to load vendors"
          message={vendorsQuery.error instanceof ApiError ? vendorsQuery.error.message : 'Failed to load vendors.'}
          onRetry={() => vendorsQuery.refetch()}
        />
      )}

      {vendorsQuery.data && (
        <section className="rounded-xl border border-slate-200 bg-white p-5 shadow-xs">
          {filtered.length === 0 ? (
            <EmptyState
              title="No active vendors found"
              description="Create a vendor record or adjust your search query."
            />
          ) : (
            <div className="overflow-x-auto">
              <table className="min-w-full divide-y divide-slate-200 text-left text-sm">
                <thead>
                  <tr className="text-xs font-medium tracking-wide text-slate-500 uppercase">
                    <th className="py-2.5 pr-4">Company</th>
                    <th className="py-2.5 pr-4">Email</th>
                    <th className="py-2.5 pr-4">GSTIN</th>
                    <th className="py-2.5 pr-4">City / State</th>
                    <th className="py-2.5">Status</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-100">
                  {filtered.map((v) => (
                    <tr key={v.id} className="hover:bg-slate-50">
                      <td className="py-3 pr-4 font-medium text-indigo-700">
                        <Link to={`/admin/vendors/${v.id}`} className="hover:underline">
                          {v.companyName}
                        </Link>
                      </td>
                      <td className="py-3 pr-4 text-slate-700">{v.email}</td>
                      <td className="py-3 pr-4 font-mono text-xs text-slate-600">{v.gstin || '—'}</td>
                      <td className="py-3 pr-4 text-slate-600">
                        {[v.city, v.state].filter(Boolean).join(', ') || '—'}
                      </td>
                      <td className="py-3">
                        <span className="inline-flex items-center rounded-md bg-emerald-50 px-2 py-0.5 text-xs font-medium text-emerald-700 ring-1 ring-emerald-600/20 ring-inset">
                          {v.isActive ? 'Active' : 'Inactive'}
                        </span>
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}
        </section>
      )}
    </div>
  );
}
