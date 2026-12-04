import {
  Building2,
  ClipboardCheck,
  CreditCard,
  FilePlus2,
  FileSpreadsheet,
  FileText,
  History,
  LayoutDashboard,
  LogOut,
  Menu,
  Receipt,
  Settings,
  Shield,
  ShieldCheck,
  Users,
  X,
} from 'lucide-react';
import { useState } from 'react';
import { NavLink, Outlet } from 'react-router-dom';
import { useAuth } from '../../hooks/useAuth';
import { ROLE_DASHBOARD_PATHS, ROLE_LABELS, type EmployeeRole } from '../../types/auth';

const ROLE_NAV_ITEMS: Record<EmployeeRole, Array<{ label: string; to: string; icon: typeof LayoutDashboard }>> = {
  EMPLOYEE: [
    { label: 'Dashboard', to: ROLE_DASHBOARD_PATHS.EMPLOYEE, icon: LayoutDashboard },
    { label: 'Purchase Requests', to: '/employee/purchase-requests', icon: FileText },
    { label: 'New Request', to: '/employee/purchase-requests/new', icon: FilePlus2 },
  ],
  MANAGER: [
    { label: 'Dashboard', to: ROLE_DASHBOARD_PATHS.MANAGER, icon: LayoutDashboard },
    { label: 'Pending Approvals', to: '/manager/approvals', icon: ClipboardCheck },
    { label: 'Approval History', to: '/manager/history', icon: History },
  ],
  FINANCE: [
    { label: 'Dashboard', to: ROLE_DASHBOARD_PATHS.FINANCE, icon: LayoutDashboard },
    { label: 'Vendors', to: '/finance/vendors', icon: Building2 },
    { label: 'Purchase Orders', to: '/finance/purchase-orders', icon: FileSpreadsheet },
    { label: 'Invoices', to: '/finance/invoices', icon: Receipt },
    { label: 'Payments', to: '/finance/payments', icon: CreditCard },
  ],
  AUDITOR: [
    { label: 'Overview', to: ROLE_DASHBOARD_PATHS.AUDITOR, icon: LayoutDashboard },
    { label: 'Audit Trail', to: '/auditor/audit-events', icon: Shield },
    { label: 'Vendors', to: '/auditor/vendors', icon: Building2 },
    { label: 'Purchase Orders', to: '/auditor/purchase-orders', icon: FileSpreadsheet },
    { label: 'Invoices', to: '/auditor/invoices', icon: Receipt },
    { label: 'Payments', to: '/auditor/payments', icon: CreditCard },
  ],
  ADMIN: [
    { label: 'Overview', to: ROLE_DASHBOARD_PATHS.ADMIN, icon: LayoutDashboard },
    { label: 'Users & Roles', to: '/admin/users', icon: Users },
    { label: 'Vendors', to: '/admin/vendors', icon: Building2 },
    { label: 'Settings', to: '/admin/settings', icon: Settings },
  ],
};

export function AppLayout() {
  const { user, logout } = useAuth();
  const [mobileMenuOpen, setMobileMenuOpen] = useState(false);

  if (!user) return null;

  const navItems = ROLE_NAV_ITEMS[user.role];

  const navList = (
    <nav className="flex-1 space-y-1 px-3 py-4" aria-label="Main navigation">
      {navItems.map((item) => {
        const Icon = item.icon;
        return (
          <NavLink
            key={item.to}
            to={item.to}
            onClick={() => setMobileMenuOpen(false)}
            className={({ isActive }) =>
              `flex items-center gap-3 rounded-lg px-3 py-2 text-sm font-medium transition ${
                isActive
                  ? 'bg-indigo-50 text-indigo-700'
                  : 'text-slate-600 hover:bg-slate-100 hover:text-slate-900'
              }`
            }
          >
            <Icon className="h-4 w-4 shrink-0" aria-hidden="true" />
            <span>{item.label}</span>
          </NavLink>
        );
      })}
    </nav>
  );

  return (
    <div className="flex min-h-screen bg-slate-50 text-slate-900">
      {/* Desktop sidebar */}
      <aside className="hidden w-64 shrink-0 flex-col border-r border-slate-200 bg-white lg:flex">
        <div className="flex h-16 items-center gap-2.5 border-b border-slate-200 px-5">
          <div className="flex h-8 w-8 items-center justify-center rounded-lg bg-indigo-600 text-white">
            <ShieldCheck className="h-4 w-4" aria-hidden="true" />
          </div>
          <div>
            <span className="text-sm font-semibold tracking-tight text-slate-900">ProcureFlow</span>
            <p className="text-[11px] text-slate-500">Procurement Platform</p>
          </div>
        </div>
        {navList}
        <div className="border-t border-slate-200 p-4">
          <p className="truncate text-xs font-medium text-slate-900">{user.email}</p>
          <p className="mt-0.5 text-xs text-slate-500">{ROLE_LABELS[user.role]}</p>
        </div>
      </aside>

      {/* Mobile sidebar drawer */}
      {mobileMenuOpen && (
        <div className="fixed inset-0 z-40 flex lg:hidden" role="dialog" aria-modal="true">
          <div
            className="fixed inset-0 bg-slate-900/40"
            onClick={() => setMobileMenuOpen(false)}
            aria-hidden="true"
          />
          <aside className="relative z-50 flex w-64 flex-col bg-white shadow-xl">
            <div className="flex h-16 items-center justify-between border-b border-slate-200 px-5">
              <div className="flex items-center gap-2">
                <div className="flex h-8 w-8 items-center justify-center rounded-lg bg-indigo-600 text-white">
                  <ShieldCheck className="h-4 w-4" aria-hidden="true" />
                </div>
                <span className="text-sm font-semibold text-slate-900">ProcureFlow</span>
              </div>
              <button
                type="button"
                onClick={() => setMobileMenuOpen(false)}
                aria-label="Close navigation menu"
                className="rounded-lg p-1.5 text-slate-500 hover:bg-slate-100"
              >
                <X className="h-5 w-5" />
              </button>
            </div>
            {navList}
          </aside>
        </div>
      )}

      {/* Main content shell */}
      <div className="flex min-w-0 flex-1 flex-col">
        <header className="sticky top-0 z-20 flex h-16 items-center justify-between border-b border-slate-200 bg-white px-4 sm:px-6">
          <div className="flex items-center gap-3">
            <button
              type="button"
              onClick={() => setMobileMenuOpen(true)}
              aria-label="Open navigation menu"
              className="rounded-lg p-1.5 text-slate-600 hover:bg-slate-100 lg:hidden"
            >
              <Menu className="h-5 w-5" />
            </button>
            <span className="inline-flex items-center rounded-md bg-slate-100 px-2.5 py-1 text-xs font-medium text-slate-700">
              {ROLE_LABELS[user.role]} Workspace
            </span>
          </div>

          <div className="flex items-center gap-3">
            <div className="hidden text-right sm:block">
              <p className="text-xs font-medium text-slate-900">{user.email}</p>
              <p className="text-[11px] text-slate-500">{ROLE_LABELS[user.role]}</p>
            </div>
            <button
              type="button"
              onClick={() => logout()}
              className="inline-flex items-center gap-1.5 rounded-lg border border-slate-300 bg-white px-3 py-1.5 text-xs font-medium text-slate-700 transition hover:bg-slate-50"
            >
              <LogOut className="h-3.5 w-3.5" aria-hidden="true" />
              <span>Sign out</span>
            </button>
          </div>
        </header>

        <main className="flex-1 p-4 sm:p-6 lg:p-8">
          <div className="mx-auto max-w-7xl">
            <Outlet />
          </div>
        </main>
      </div>
    </div>
  );
}
