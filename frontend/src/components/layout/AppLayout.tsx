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
  PanelLeftClose,
  PanelLeftOpen,
  Receipt,
  Settings,
  Shield,
  Users,
  X,
} from 'lucide-react';
import { useState } from 'react';
import { NavLink, Outlet } from 'react-router-dom';
import { useAuth } from '../../hooks/useAuth';
import { ROLE_DASHBOARD_PATHS, ROLE_LABELS, type EmployeeRole } from '../../types/auth';
import { BrandLogo } from '../common/BrandLogo';
import { ThemeToggle } from '../common/ThemeToggle';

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
  const [sidebarCollapsed, setSidebarCollapsed] = useState(false);

  if (!user) return null;

  const navItems = ROLE_NAV_ITEMS[user.role];

  const renderNavList = (collapsed = false) => (
    <nav className="flex-1 space-y-1 px-3 py-4" aria-label="Main navigation">
      {navItems.map((item) => {
        const Icon = item.icon;
        return (
          <NavLink
            key={item.to}
            to={item.to}
            title={collapsed ? item.label : undefined}
            aria-label={collapsed ? item.label : undefined}
            onClick={() => setMobileMenuOpen(false)}
            className={({ isActive }) =>
              `flex items-center ${collapsed ? 'justify-center px-2' : 'gap-3 px-3'} rounded-lg py-2 text-sm font-medium transition ${
                isActive
                  ? 'bg-[var(--sidebar-active)] text-[var(--accent-foreground)]'
                  : 'text-[var(--sidebar-foreground)] hover:bg-[var(--surface-muted)] hover:text-[var(--foreground)]'
              }`
            }
          >
            <Icon className="h-4 w-4 shrink-0" aria-hidden="true" />
            {!collapsed && <span>{item.label}</span>}
          </NavLink>
        );
      })}
    </nav>
  );

  return (
    <div className="flex min-h-screen bg-[var(--background)] text-[var(--foreground)]">
      {/* Desktop sidebar */}
      <aside
        className={`hidden shrink-0 flex-col border-r border-[var(--border)] bg-[var(--sidebar-background)] transition-all lg:flex ${
          sidebarCollapsed ? 'w-18' : 'w-64'
        }`}
      >
        <div
          className={`flex h-16 items-center border-b border-[var(--border)] ${
            sidebarCollapsed ? 'justify-center px-2' : 'justify-between px-4'
          }`}
        >
          <BrandLogo variant={sidebarCollapsed ? 'icon' : 'full'} />
          {!sidebarCollapsed && (
            <button
              type="button"
              onClick={() => setSidebarCollapsed(true)}
              aria-label="Collapse sidebar"
              title="Collapse sidebar"
              className="rounded-lg p-1.5 text-[var(--muted-foreground)] transition hover:bg-[var(--surface-muted)] hover:text-[var(--foreground)]"
            >
              <PanelLeftClose className="h-4 w-4" aria-hidden="true" />
            </button>
          )}
        </div>
        {sidebarCollapsed && (
          <div className="flex justify-center border-b border-[var(--border)] py-2">
            <button
              type="button"
              onClick={() => setSidebarCollapsed(false)}
              aria-label="Expand sidebar"
              title="Expand sidebar"
              className="rounded-lg p-1.5 text-[var(--muted-foreground)] transition hover:bg-[var(--surface-muted)] hover:text-[var(--foreground)]"
            >
              <PanelLeftOpen className="h-4 w-4" aria-hidden="true" />
            </button>
          </div>
        )}
        {renderNavList(sidebarCollapsed)}
        {!sidebarCollapsed && (
          <div className="border-t border-[var(--border)] p-4">
            <p className="truncate text-xs font-medium text-[var(--foreground)]">{user.email}</p>
            <p className="mt-0.5 text-xs text-[var(--muted-foreground)]">{ROLE_LABELS[user.role]}</p>
          </div>
        )}
      </aside>

      {/* Mobile sidebar drawer */}
      {mobileMenuOpen && (
        <div
          className="fixed inset-0 z-40 flex lg:hidden"
          role="dialog"
          aria-modal="true"
          aria-label="Mobile navigation menu"
          onKeyDown={(e) => {
            if (e.key === 'Escape') setMobileMenuOpen(false);
          }}
        >
          <div
            className="fixed inset-0 bg-slate-900/50"
            onClick={() => setMobileMenuOpen(false)}
            aria-hidden="true"
          />
          <aside className="relative z-50 flex w-64 flex-col bg-[var(--sidebar-background)] shadow-xl">
            <div className="flex h-16 items-center justify-between border-b border-[var(--border)] px-4">
              <BrandLogo variant="full" />
              <button
                type="button"
                onClick={() => setMobileMenuOpen(false)}
                aria-label="Close navigation menu"
                className="rounded-lg p-1.5 text-[var(--muted-foreground)] hover:bg-[var(--surface-muted)]"
              >
                <X className="h-5 w-5" />
              </button>
            </div>
            {renderNavList(false)}
          </aside>
        </div>
      )}

      {/* Main content shell */}
      <div className="flex min-w-0 flex-1 flex-col">
        <header className="sticky top-0 z-20 flex h-16 items-center justify-between border-b border-[var(--border)] bg-[var(--surface)] px-4 sm:px-6">
          <div className="flex items-center gap-3">
            <button
              type="button"
              onClick={() => setMobileMenuOpen(true)}
              aria-label="Open navigation menu"
              className="rounded-lg p-1.5 text-[var(--muted-foreground)] hover:bg-[var(--surface-muted)] lg:hidden"
            >
              <Menu className="h-5 w-5" />
            </button>
            <span className="inline-flex items-center rounded-md bg-[var(--surface-muted)] px-2.5 py-1 text-xs font-medium text-[var(--foreground)]">
              {ROLE_LABELS[user.role]} Workspace
            </span>
          </div>

          <div className="flex items-center gap-3">
            <ThemeToggle />
            <div className="hidden text-right sm:block">
              <p className="text-xs font-medium text-[var(--foreground)]">{user.email}</p>
              <p className="text-[11px] text-[var(--muted-foreground)]">{ROLE_LABELS[user.role]}</p>
            </div>
            <button
              type="button"
              onClick={() => logout()}
              className="inline-flex items-center gap-1.5 rounded-lg border border-[var(--border)] bg-[var(--surface)] px-3 py-1.5 text-xs font-medium text-[var(--foreground)] transition hover:bg-[var(--surface-muted)]"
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
