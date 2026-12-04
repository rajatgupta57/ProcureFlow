import { useQuery } from '@tanstack/react-query';
import { CheckCircle2, ChevronLeft, ChevronRight, Plus, Search } from 'lucide-react';
import { useState } from 'react';
import { Link, useLocation } from 'react-router-dom';
import { DashboardErrorState, DashboardLoadingState, EmptyState } from '../../components/common/StatePanels';
import { useAuth } from '../../hooks/useAuth';
import { adminService } from '../../services/adminService';
import { ApiError } from '../../services/apiClient';

export function VendorsListPage() {
  const location = useLocation();
  const { user } = useAuth();
  const isAuditor = user?.role === 'AUDITOR';
  const basePath = isAuditor
    ? '/auditor/vendors'
    : location.pathname.startsWith('/finance')
      ? '/finance/vendors'
      : '/admin/vendors';
  const notice = (location.state as { notice?: string } | null)?.notice ?? null;
  const [searchTerm, setSearchTerm] = useState('');
  const [activeFilter, setActiveFilter] = useState<'' | 'true' | 'false'>('');
  const [page, setPage] = useState(0);
  const [size, setSize] = useState(10);

  const activeParam = activeFilter === '' ? undefined : activeFilter === 'true';

  const vendorsQuery = useQuery({
    queryKey: ['admin', 'vendors', 'search', activeFilter, searchTerm.trim(), page, size],
    queryFn: () =>
      adminService.searchVendors({
        active: activeParam,
        search: searchTerm.trim() || undefined,
        page,
        size,
      }),
  });

  const vendors = vendorsQuery.data?.content ?? [];

  return (
    <div className="space-y-6">
      <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
        <div>
          <h1 className="text-xl font-semibold text-slate-900">Vendors</h1>
          <p className="mt-1 text-sm text-slate-600">
            {isAuditor
              ? 'Read-only directory of supplier master records, status, and tax identifiers.'
              : 'Manage supplier master records, active/inactive status, contact details, and tax identifiers.'}
          </p>
        </div>
        {!isAuditor && (
          <Link
            to={`${basePath}/new`}
            className="inline-flex items-center justify-center gap-1.5 rounded-lg bg-indigo-600 px-4 py-2 text-sm font-medium text-white hover:bg-indigo-700"
          >
            <Plus className="h-4 w-4" aria-hidden="true" />
            New Vendor
          </Link>
        )}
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

      <div className="flex flex-wrap items-end gap-3 rounded-xl border border-slate-200 bg-white p-4 shadow-xs">
        <div className="min-w-[220px] flex-1">
          <label htmlFor="vendor-search" className="block text-xs font-medium text-slate-600">
            Search
          </label>
          <div className="relative mt-1 max-w-sm">
            <Search className="pointer-events-none absolute top-1/2 left-3 h-4 w-4 -translate-y-1/2 text-slate-400" />
            <input
              id="vendor-search"
              type="text"
              placeholder="Search by company, email, or GSTIN..."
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
          <label htmlFor="vendor-status-filter" className="block text-xs font-medium text-slate-600">
            Status
          </label>
          <select
            id="vendor-status-filter"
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
        <div>
          <label htmlFor="vendor-page-size" className="block text-xs font-medium text-slate-600">
            Page Size
          </label>
          <select
            id="vendor-page-size"
            value={size}
            onChange={(e) => {
              setSize(Number(e.target.value));
              setPage(0);
            }}
            className="mt-1 rounded-lg border border-slate-300 bg-white px-3 py-1.5 text-xs text-slate-800"
          >
            <option value={10}>10</option>
            <option value={20}>20</option>
            <option value={50}>50</option>
          </select>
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
          {vendors.length === 0 ? (
            <EmptyState
              title="No vendors found"
              description="Create a vendor record or adjust your search query."
            />
          ) : (
            <>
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
                    {vendors.map((v) => (
                      <tr key={v.id} className="hover:bg-slate-50">
                        <td className="py-3 pr-4 font-medium text-indigo-700">
                          <Link to={`${basePath}/${v.id}`} className="hover:underline">
                            {v.companyName}
                          </Link>
                        </td>
                        <td className="py-3 pr-4 text-slate-700">{v.email}</td>
                        <td className="py-3 pr-4 font-mono text-xs text-slate-600">{v.gstin || '—'}</td>
                        <td className="py-3 pr-4 text-slate-600">
                          {[v.city, v.state].filter(Boolean).join(', ') || '—'}
                        </td>
                        <td className="py-3">
                          <span
                            className={`inline-flex items-center rounded-md px-2 py-0.5 text-xs font-medium ring-1 ring-inset ${
                              v.isActive
                                ? 'bg-emerald-50 text-emerald-700 ring-emerald-600/20'
                                : 'bg-slate-100 text-slate-600 ring-slate-500/20'
                            }`}
                          >
                            {v.isActive ? 'Active' : 'Inactive'}
                          </span>
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>

              <div className="mt-4 flex flex-col items-center justify-between gap-3 border-t border-slate-100 pt-4 text-xs text-slate-600 sm:flex-row">
                <span>
                  Page {vendorsQuery.data.page + 1} of {Math.max(1, vendorsQuery.data.totalPages)} (
                  {vendorsQuery.data.totalElements} total)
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
                    disabled={vendorsQuery.data.last}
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
    </div>
  );
}
