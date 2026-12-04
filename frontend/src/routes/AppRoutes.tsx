import { Navigate, Route, Routes } from 'react-router-dom';
import { AppLayout } from '../components/layout/AppLayout';
import { AdminDashboardPage } from '../features/admin/AdminDashboardPage';
import { CreateUserPage } from '../features/admin/CreateUserPage';
import { SystemSettingsPage } from '../features/admin/SystemSettingsPage';
import { UserDetailsPage } from '../features/admin/UserDetailsPage';
import { UsersListPage } from '../features/admin/UsersListPage';
import { VendorDetailsPage } from '../features/admin/VendorDetailsPage';
import { VendorFormPage } from '../features/admin/VendorFormPage';
import { VendorsListPage } from '../features/admin/VendorsListPage';
import { AuditorDashboardPage } from '../features/auditor/AuditorDashboardPage';
import { AuditEventDetailsPage } from '../features/auditor/AuditEventDetailsPage';
import { AuditEventsListPage } from '../features/auditor/AuditEventsListPage';
import { LoginPage } from '../features/auth/LoginPage';
import { UnauthorizedPage } from '../features/auth/UnauthorizedPage';
import { EmployeeDashboardPage } from '../features/employee/EmployeeDashboardPage';
import { CreatePurchaseRequestPage } from '../features/employee/CreatePurchaseRequestPage';
import { PurchaseRequestDetailsPage } from '../features/employee/PurchaseRequestDetailsPage';
import { PurchaseRequestsListPage } from '../features/employee/PurchaseRequestsListPage';
import { CreatePurchaseOrderPage } from '../features/finance/CreatePurchaseOrderPage';
import { FinanceDashboardPage } from '../features/finance/FinanceDashboardPage';
import { InvoiceDetailsPage } from '../features/finance/InvoiceDetailsPage';
import { InvoicesListPage } from '../features/finance/InvoicesListPage';
import { PaymentsListPage } from '../features/finance/PaymentsListPage';
import { PurchaseOrderDetailsPage } from '../features/finance/PurchaseOrderDetailsPage';
import { PurchaseOrdersListPage } from '../features/finance/PurchaseOrdersListPage';
import { ApprovalHistoryPage } from '../features/manager/ApprovalHistoryPage';
import { ApprovalReviewPage } from '../features/manager/ApprovalReviewPage';
import { ManagerDashboardPage } from '../features/manager/ManagerDashboardPage';
import { PendingApprovalsPage } from '../features/manager/PendingApprovalsPage';
import { VendorUploadPage } from '../features/vendor/VendorUploadPage';
import { useAuth } from '../hooks/useAuth';
import { ROLE_DASHBOARD_PATHS } from '../types/auth';
import { ProtectedRoute } from './ProtectedRoute';

function RoleHomeRedirect() {
  const { isAuthenticated, user } = useAuth();
  if (!isAuthenticated || !user) {
    return <Navigate to="/login" replace />;
  }
  return <Navigate to={ROLE_DASHBOARD_PATHS[user.role]} replace />;
}

export function AppRoutes() {
  return (
    <Routes>
      <Route path="/login" element={<LoginPage />} />
      <Route path="/unauthorized" element={<UnauthorizedPage />} />
      <Route path="/vendor-upload/:token" element={<VendorUploadPage />} />
      <Route path="/" element={<RoleHomeRedirect />} />

      <Route element={<ProtectedRoute allowedRoles={['EMPLOYEE']} />}>
        <Route element={<AppLayout />}>
          <Route path="/dashboard/employee" element={<EmployeeDashboardPage />} />
          <Route path="/employee/purchase-requests" element={<PurchaseRequestsListPage />} />
          <Route path="/employee/purchase-requests/new" element={<CreatePurchaseRequestPage />} />
          <Route path="/employee/purchase-requests/:requestId" element={<PurchaseRequestDetailsPage />} />
          <Route path="/employee/purchase-requests/:requestId/edit" element={<CreatePurchaseRequestPage />} />
        </Route>
      </Route>

      <Route element={<ProtectedRoute allowedRoles={['MANAGER']} />}>
        <Route element={<AppLayout />}>
          <Route path="/dashboard/manager" element={<ManagerDashboardPage />} />
          <Route path="/manager/approvals" element={<PendingApprovalsPage />} />
          <Route path="/manager/approvals/:requestId" element={<ApprovalReviewPage />} />
          <Route path="/manager/history" element={<ApprovalHistoryPage />} />
        </Route>
      </Route>

      <Route element={<ProtectedRoute allowedRoles={['FINANCE']} />}>
        <Route element={<AppLayout />}>
          <Route path="/dashboard/finance" element={<FinanceDashboardPage />} />
          <Route path="/finance/purchase-orders" element={<PurchaseOrdersListPage />} />
          <Route path="/finance/purchase-orders/new" element={<CreatePurchaseOrderPage />} />
          <Route path="/finance/purchase-orders/:poId" element={<PurchaseOrderDetailsPage />} />
          <Route path="/finance/invoices" element={<InvoicesListPage />} />
          <Route path="/finance/invoices/:invoiceId" element={<InvoiceDetailsPage />} />
          <Route path="/finance/payments" element={<PaymentsListPage />} />
          <Route path="/finance/vendors" element={<VendorsListPage />} />
          <Route path="/finance/vendors/new" element={<VendorFormPage />} />
          <Route path="/finance/vendors/:vendorId" element={<VendorDetailsPage />} />
          <Route path="/finance/vendors/:vendorId/edit" element={<VendorFormPage />} />
        </Route>
      </Route>

      <Route element={<ProtectedRoute allowedRoles={['AUDITOR']} />}>
        <Route element={<AppLayout />}>
          <Route path="/dashboard/auditor" element={<AuditorDashboardPage />} />
          <Route path="/auditor/audit-events" element={<AuditEventsListPage />} />
          <Route path="/auditor/audit-events/:eventId" element={<AuditEventDetailsPage />} />
          <Route path="/auditor/vendors" element={<VendorsListPage />} />
          <Route path="/auditor/vendors/:vendorId" element={<VendorDetailsPage />} />
          <Route path="/auditor/purchase-orders" element={<PurchaseOrdersListPage />} />
          <Route path="/auditor/purchase-orders/:poId" element={<PurchaseOrderDetailsPage />} />
          <Route path="/auditor/invoices" element={<InvoicesListPage />} />
          <Route path="/auditor/invoices/:invoiceId" element={<InvoiceDetailsPage />} />
          <Route path="/auditor/payments" element={<PaymentsListPage />} />
        </Route>
      </Route>

      <Route element={<ProtectedRoute allowedRoles={['ADMIN']} />}>
        <Route element={<AppLayout />}>
          <Route path="/dashboard/admin" element={<AdminDashboardPage />} />
          <Route path="/admin/users" element={<UsersListPage />} />
          <Route path="/admin/users/new" element={<CreateUserPage />} />
          <Route path="/admin/users/:userId" element={<UserDetailsPage />} />
          <Route path="/admin/vendors" element={<VendorsListPage />} />
          <Route path="/admin/vendors/new" element={<VendorFormPage />} />
          <Route path="/admin/vendors/:vendorId" element={<VendorDetailsPage />} />
          <Route path="/admin/vendors/:vendorId/edit" element={<VendorFormPage />} />
          <Route path="/admin/settings" element={<SystemSettingsPage />} />
        </Route>
      </Route>

      <Route path="*" element={<Navigate to="/" replace />} />
    </Routes>
  );
}
