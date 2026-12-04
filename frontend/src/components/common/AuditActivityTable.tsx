import { formatDateTime, formatEnumLabel } from '../../lib/format';
import type { AuditEventResponse } from '../../types/dashboard';
import { EmptyState } from './StatePanels';

export function AuditActivityTable({
  events,
  emptyTitle = 'No recent activity',
  emptyDescription = 'Activity events for the selected period will appear here.',
}: {
  events: AuditEventResponse[];
  emptyTitle?: string;
  emptyDescription?: string;
}) {
  if (events.length === 0) {
    return <EmptyState title={emptyTitle} description={emptyDescription} />;
  }

  return (
    <div className="overflow-x-auto">
      <table className="min-w-full divide-y divide-slate-200 text-left text-sm">
        <thead>
          <tr className="text-xs font-medium tracking-wide text-slate-500 uppercase">
            <th className="py-2.5 pr-4">Action</th>
            <th className="py-2.5 pr-4">Entity</th>
            <th className="py-2.5 pr-4">Actor</th>
            <th className="py-2.5 pr-4">Occurred</th>
            <th className="py-2.5">Details</th>
          </tr>
        </thead>
        <tbody className="divide-y divide-slate-100">
          {events.map((event) => (
            <tr key={event.id} className="align-top">
              <td className="py-3 pr-4 font-medium text-slate-900">{formatEnumLabel(event.action)}</td>
              <td className="py-3 pr-4 text-slate-600">{formatEnumLabel(event.entityType)}</td>
              <td className="py-3 pr-4 text-xs text-slate-700">
                {event.actorName ? (
                  <span>{event.actorName}</span>
                ) : (
                  <span className="font-mono text-slate-500">{event.actorId}</span>
                )}
              </td>
              <td className="py-3 pr-4 whitespace-nowrap text-slate-500">
                {formatDateTime(event.occurredAt)}
              </td>
              <td className="max-w-md truncate py-3 font-mono text-xs text-slate-500" title={event.details}>
                {event.details}
              </td>
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  );
}
