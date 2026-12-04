import { useQuery } from '@tanstack/react-query';
import { ChevronLeft, ChevronRight, RotateCcw } from 'lucide-react';
import { useState } from 'react';
import { Link } from 'react-router-dom';
import { DashboardErrorState, DashboardLoadingState, EmptyState } from '../../components/common/StatePanels';
import { formatDateTime, formatEnumLabel } from '../../lib/format';
import { ApiError } from '../../services/apiClient';
import { auditService } from '../../services/auditService';
import { AUDIT_ACTIONS, AUDIT_ENTITY_TYPES, type AuditEventFilters } from '../../types/audit';

const PAGE_SIZE = 20;

export function AuditEventsListPage() {
  const [entityType, setEntityType] = useState('');
  const [action, setAction] = useState('');
  const [actorId, setActorId] = useState('');
  const [fromDate, setFromDate] = useState('');
  const [toDate, setToDate] = useState('');
  const [dateError, setDateError] = useState<string | null>(null);
  const [appliedFilters, setAppliedFilters] = useState<AuditEventFilters>({ page: 0, size: PAGE_SIZE });

  const actorsQuery = useQuery({
    queryKey: ['auditor', 'audit-actors'],
    queryFn: () => auditService.listActors(),
  });

  const query = useQuery({
    queryKey: ['auditor', 'audit-events', appliedFilters],
    queryFn: () => auditService.search(appliedFilters),
  });

  const handleApply = (e: React.FormEvent) => {
    e.preventDefault();
    if (fromDate && toDate && fromDate > toDate) {
      setDateError('From date cannot be after To date.');
      return;
    }
    setDateError(null);
    setAppliedFilters({
      entityType: entityType || undefined,
      action: action || undefined,
      actorId: actorId.trim() || undefined,
      fromDate: fromDate || undefined,
      toDate: toDate || undefined,
      page: 0,
      size: PAGE_SIZE,
    });
  };

  const handleReset = () => {
    setEntityType('');
    setAction('');
    setActorId('');
    setFromDate('');
    setToDate('');
    setDateError(null);
    setAppliedFilters({ page: 0, size: PAGE_SIZE });
  };

  const currentPage = appliedFilters.page ?? 0;

  return (
    <div className="space-y-6">
      <div>
        <h1 className="text-xl font-semibold text-slate-900">Audit Trail</h1>
        <p className="mt-1 text-sm text-slate-600">
          Read-only, immutable log of procurement actions, approvals, and financial transitions.
        </p>
      </div>

      <form
        onSubmit={handleApply}
        className="grid grid-cols-1 gap-3 rounded-xl border border-slate-200 bg-white p-4 shadow-xs sm:grid-cols-2 lg:grid-cols-6"
      >
        <div>
          <label htmlFor="audit-entity-type" className="block text-xs font-medium text-slate-600">
            Entity Type
          </label>
          <select
            id="audit-entity-type"
            value={entityType}
            onChange={(e) => setEntityType(e.target.value)}
            className="mt-1 block w-full rounded-lg border border-slate-300 bg-white px-2.5 py-1.5 text-xs text-slate-800"
          >
            <option value="">All Entities</option>
            {AUDIT_ENTITY_TYPES.map((type) => (
              <option key={type} value={type}>
                {formatEnumLabel(type)}
              </option>
            ))}
          </select>
        </div>

        <div>
          <label htmlFor="audit-action" className="block text-xs font-medium text-slate-600">
            Action
          </label>
          <select
            id="audit-action"
            value={action}
            onChange={(e) => setAction(e.target.value)}
            className="mt-1 block w-full rounded-lg border border-slate-300 bg-white px-2.5 py-1.5 text-xs text-slate-800"
          >
            <option value="">All Actions</option>
            {AUDIT_ACTIONS.map((act) => (
              <option key={act} value={act}>
                {formatEnumLabel(act)}
              </option>
            ))}
          </select>
        </div>

        <div>
          <label htmlFor="audit-actor" className="block text-xs font-medium text-slate-600">
            Actor
          </label>
          <select
            id="audit-actor"
            value={actorId}
            onChange={(e) => setActorId(e.target.value)}
            className="mt-1 block w-full rounded-lg border border-slate-300 bg-white px-2.5 py-1.5 text-xs text-slate-800"
          >
            <option value="">All Actors</option>
            {(actorsQuery.data ?? []).map((actor) => (
              <option key={actor.id} value={actor.id}>
                {actor.fullName} ({actor.email})
              </option>
            ))}
          </select>
        </div>

        <div>
          <label htmlFor="audit-from" className="block text-xs font-medium text-slate-600">
            From Date
          </label>
          <input
            id="audit-from"
            type="date"
            value={fromDate}
            onChange={(e) => setFromDate(e.target.value)}
            className="mt-1 block w-full rounded-lg border border-slate-300 px-2.5 py-1.5 text-xs text-slate-800"
          />
        </div>

        <div>
          <label htmlFor="audit-to" className="block text-xs font-medium text-slate-600">
            To Date
          </label>
          <input
            id="audit-to"
            type="date"
            value={toDate}
            onChange={(e) => setToDate(e.target.value)}
            className="mt-1 block w-full rounded-lg border border-slate-300 px-2.5 py-1.5 text-xs text-slate-800"
          />
        </div>

        <div className="flex items-end gap-2">
          <button
            type="submit"
            className="rounded-lg bg-indigo-600 px-3 py-1.5 text-xs font-medium text-white hover:bg-indigo-700"
          >
            Filter
          </button>
          <button
            type="button"
            onClick={handleReset}
            className="inline-flex items-center gap-1 rounded-lg border border-slate-300 bg-white px-3 py-1.5 text-xs font-medium text-slate-700 hover:bg-slate-50"
          >
            <RotateCcw className="h-3 w-3" aria-hidden="true" />
            Reset
          </button>
        </div>

        {dateError && <p className="text-xs text-red-600 sm:col-span-2 lg:col-span-6">{dateError}</p>}
      </form>

      {query.isLoading && <DashboardLoadingState label="Loading audit events..." />}

      {query.isError && (
        <DashboardErrorState
          title="Unable to load audit events"
          message={query.error instanceof ApiError ? query.error.message : 'Failed to load audit events.'}
          onRetry={() => query.refetch()}
        />
      )}

      {query.data && (
        <section className="rounded-xl border border-slate-200 bg-white p-5 shadow-xs">
          {query.data.items.length === 0 ? (
            <EmptyState
              title="No audit events found"
              description="Adjust your filters to inspect other audit records."
            />
          ) : (
            <>
              <div className="overflow-x-auto">
                <table className="min-w-full divide-y divide-slate-200 text-left text-sm">
                  <thead>
                    <tr className="text-xs font-medium tracking-wide text-slate-500 uppercase">
                      <th className="py-2.5 pr-4">Action</th>
                      <th className="py-2.5 pr-4">Entity Type</th>
                      <th className="py-2.5 pr-4">Entity ID</th>
                      <th className="py-2.5 pr-4">Actor</th>
                      <th className="py-2.5 pr-4">Occurred At</th>
                      <th className="py-2.5 text-right">Details</th>
                    </tr>
                  </thead>
                  <tbody className="divide-y divide-slate-100">
                    {query.data.items.map((event) => (
                      <tr key={event.id} className="hover:bg-slate-50">
                        <td className="py-3 pr-4 font-medium text-slate-900">
                          {formatEnumLabel(event.action)}
                        </td>
                        <td className="py-3 pr-4 text-slate-600">{formatEnumLabel(event.entityType)}</td>
                        <td className="py-3 pr-4 font-mono text-xs text-slate-600">{event.entityId}</td>
                        <td className="py-3 pr-4 text-xs text-slate-700">
                          {event.actorName ? (
                            <div>
                              <span className="font-medium text-slate-900">{event.actorName}</span>
                              {event.actorEmail && (
                                <span className="block text-[11px] text-slate-500">{event.actorEmail}</span>
                              )}
                            </div>
                          ) : (
                            <span className="font-mono text-slate-600">{event.actorId}</span>
                          )}
                        </td>
                        <td className="py-3 pr-4 whitespace-nowrap text-slate-500">
                          {formatDateTime(event.occurredAt)}
                        </td>
                        <td className="py-3 text-right">
                          <Link
                            to={`/auditor/audit-events/${event.id}`}
                            state={{ event }}
                            className="rounded-lg border border-slate-300 bg-white px-2.5 py-1 text-xs font-medium text-slate-700 hover:bg-slate-50"
                          >
                            Inspect
                          </Link>
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>

              <div className="mt-4 flex flex-col items-center justify-between gap-3 border-t border-slate-100 pt-4 text-xs text-slate-600 sm:flex-row">
                <span>
                  Page {query.data.page + 1} of {Math.max(1, query.data.totalPages)} ({query.data.totalElements}{' '}
                  total)
                </span>
                <div className="flex items-center gap-2">
                  <button
                    type="button"
                    disabled={currentPage === 0}
                    onClick={() =>
                      setAppliedFilters((prev) => ({ ...prev, page: Math.max(0, (prev.page ?? 0) - 1) }))
                    }
                    className="inline-flex items-center gap-1 rounded-lg border border-slate-300 bg-white px-3 py-1.5 font-medium text-slate-700 hover:bg-slate-50 disabled:opacity-50"
                  >
                    <ChevronLeft className="h-3.5 w-3.5" aria-hidden="true" />
                    Previous
                  </button>
                  <button
                    type="button"
                    disabled={query.data.last}
                    onClick={() =>
                      setAppliedFilters((prev) => ({ ...prev, page: (prev.page ?? 0) + 1 }))
                    }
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
