import { useQuery } from '@tanstack/react-query';
import { ArrowLeft, Shield } from 'lucide-react';
import { Link, useLocation, useParams } from 'react-router-dom';
import { DashboardErrorState, DashboardLoadingState } from '../../components/common/StatePanels';
import { formatDateTime, formatEnumLabel } from '../../lib/format';
import { ApiError } from '../../services/apiClient';
import { auditService } from '../../services/auditService';
import type { AuditEventResponse } from '../../types/dashboard';

function parseDetails(raw: string): Record<string, unknown> | null {
  try {
    const parsed = JSON.parse(raw) as unknown;
    if (parsed && typeof parsed === 'object' && !Array.isArray(parsed)) {
      return parsed as Record<string, unknown>;
    }
    return null;
  } catch {
    return null;
  }
}

export function AuditEventDetailsPage() {
  const { eventId } = useParams<{ eventId: string }>();
  const location = useLocation();
  const stateEvent = (location.state as { event?: AuditEventResponse } | null)?.event ?? null;

  const fallbackQuery = useQuery({
    queryKey: ['auditor', 'audit-event-lookup', eventId],
    queryFn: async () => {
      const page = await auditService.search({ page: 0, size: 100 });
      const found = page.items.find((item) => item.id === eventId);
      if (!found) {
        throw new ApiError(404, 'Not Found', 'Audit event not found in recent records.');
      }
      return found;
    },
    enabled: Boolean(eventId && !stateEvent),
  });

  const event = stateEvent ?? fallbackQuery.data ?? null;
  const parsed = event ? parseDetails(event.details) : null;

  const hasObjectSnapshot = Boolean(parsed && ('previous' in parsed || 'new' in parsed));
  const hasStatusSnapshot = Boolean(parsed && ('previousStatus' in parsed || 'newStatus' in parsed));

  return (
    <div className="space-y-6">
      <div className="flex items-center justify-between">
        <Link
          to="/auditor/audit-events"
          className="inline-flex items-center gap-1 text-xs font-medium text-slate-600 hover:text-slate-900"
        >
          <ArrowLeft className="h-3.5 w-3.5" aria-hidden="true" />
          Back to audit trail
        </Link>
        <span className="inline-flex items-center gap-1 rounded-md bg-slate-100 px-2.5 py-1 text-xs font-medium text-slate-600">
          <Shield className="h-3.5 w-3.5" aria-hidden="true" />
          Read-only Record
        </span>
      </div>

      {!stateEvent && fallbackQuery.isLoading && <DashboardLoadingState label="Loading audit event..." />}

      {!stateEvent && fallbackQuery.isError && (
        <DashboardErrorState
          title="Audit event unavailable"
          message={
            fallbackQuery.error instanceof ApiError
              ? fallbackQuery.error.message
              : 'Unable to load audit event.'
          }
        />
      )}

      {event && (
        <>
          <section className="rounded-xl border border-slate-200 bg-white p-6 shadow-xs">
            <h1 className="text-xl font-semibold text-slate-900">{formatEnumLabel(event.action)}</h1>
            <p className="mt-1 font-mono text-xs text-slate-500">Event ID: {event.id}</p>

            <dl className="mt-6 grid grid-cols-1 gap-4 border-t border-slate-100 pt-5 text-sm sm:grid-cols-2 lg:grid-cols-4">
              <div>
                <dt className="text-xs font-medium text-slate-500">Entity Type</dt>
                <dd className="mt-1 font-medium text-slate-900">{formatEnumLabel(event.entityType)}</dd>
              </div>
              <div>
                <dt className="text-xs font-medium text-slate-500">Entity ID</dt>
                <dd className="mt-1 truncate font-mono text-xs text-slate-800">{event.entityId}</dd>
              </div>
              <div>
                <dt className="text-xs font-medium text-slate-500">Actor ID</dt>
                <dd className="mt-1 truncate font-mono text-xs text-slate-800">{event.actorId}</dd>
              </div>
              <div>
                <dt className="text-xs font-medium text-slate-500">Occurred At</dt>
                <dd className="mt-1 text-slate-800">{formatDateTime(event.occurredAt)}</dd>
              </div>
            </dl>
          </section>

          {(hasObjectSnapshot || hasStatusSnapshot) && parsed && (
            <section className="rounded-xl border border-slate-200 bg-white p-6 shadow-xs">
              <h2 className="text-sm font-semibold text-slate-900">Before / After Snapshot</h2>
              <div className="mt-4 grid grid-cols-1 gap-4 sm:grid-cols-2">
                <div className="rounded-lg border border-slate-200 bg-slate-50 p-4">
                  <h3 className="text-xs font-semibold text-slate-500 uppercase">Previous State</h3>
                  <pre className="mt-2 overflow-x-auto font-mono text-xs text-slate-800">
                    {JSON.stringify(
                      hasObjectSnapshot ? parsed.previous ?? null : parsed.previousStatus ?? null,
                      null,
                      2,
                    )}
                  </pre>
                </div>
                <div className="rounded-lg border border-slate-200 bg-slate-50 p-4">
                  <h3 className="text-xs font-semibold text-slate-500 uppercase">New State</h3>
                  <pre className="mt-2 overflow-x-auto font-mono text-xs text-slate-800">
                    {JSON.stringify(
                      hasObjectSnapshot ? parsed.new ?? null : parsed.newStatus ?? null,
                      null,
                      2,
                    )}
                  </pre>
                </div>
              </div>
            </section>
          )}

          <section className="rounded-xl border border-slate-200 bg-white p-6 shadow-xs">
            <h2 className="text-sm font-semibold text-slate-900">Event Metadata</h2>
            <pre className="mt-4 overflow-x-auto rounded-lg bg-slate-50 p-4 font-mono text-xs text-slate-800">
              {parsed ? JSON.stringify(parsed, null, 2) : event.details}
            </pre>
          </section>
        </>
      )}
    </div>
  );
}
