import { screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { AppRoutes } from '../routes/AppRoutes';
import { adminService } from '../services/adminService';
import { ApiError } from '../services/apiClient';
import type { EmployeeResponse, UserResponse } from '../types/admin';
import type { VendorResponse } from '../types/finance';
import { createTestJwt, renderWithProviders } from './testUtils';

const sampleEmployee = (overrides?: Partial<EmployeeResponse>): EmployeeResponse => ({
  id: '22222222-2222-2222-2222-222222222222',
  fullName: 'Alice Employee',
  email: 'alice@procureflow.test',
  managerId: null,
  active: true,
  createdAt: '2026-12-01T10:00:00Z',
  updatedAt: '2026-12-01T10:00:00Z',
  ...overrides,
});

const sampleVendor = (overrides?: Partial<VendorResponse>): VendorResponse => ({
  id: '33333333-3333-3333-3333-333333333333',
  companyName: 'Apex Hardware',
  contactPerson: 'Suresh',
  email: 'billing@apex.test',
  phone: '+91 9876543210',
  gstin: '27AABCU9603R1ZM',
  address: 'MG Road',
  city: 'Bengaluru',
  state: 'Karnataka',
  pincode: '560001',
  isActive: true,
  createdAt: '2026-12-01T10:00:00',
  updatedAt: '2026-12-01T10:00:00',
  ...overrides,
});

describe('Admin Portal', () => {
  beforeEach(() => {
    vi.restoreAllMocks();
  });

  it('validates and provisions a new user with any supported role', async () => {
    const user = userEvent.setup();
    const created: UserResponse = {
      id: '44444444-4444-4444-4444-444444444444',
      fullName: 'Fin Lead',
      email: 'finlead@procureflow.test',
      role: 'FINANCE',
      managerId: null,
      active: true,
      createdAt: '2026-12-01T10:00:00Z',
      updatedAt: '2026-12-01T10:00:00Z',
    };
    const provisionSpy = vi.spyOn(adminService, 'provisionUser').mockResolvedValue(created);
    vi.spyOn(adminService, 'listEmployees').mockResolvedValue([]);

    renderWithProviders(<AppRoutes />, {
      initialEntries: ['/admin/users/new'],
      token: createTestJwt('ADMIN'),
    });

    await user.click(screen.getByRole('button', { name: /create user/i }));
    expect(await screen.findByText('Full name is required')).toBeInTheDocument();
    expect(screen.getByText('Password must be between 8 and 72 characters')).toBeInTheDocument();
    expect(provisionSpy).not.toHaveBeenCalled();

    await user.type(screen.getByLabelText(/full name/i), 'Fin Lead');
    await user.type(screen.getByLabelText(/corporate email/i), 'finlead@procureflow.test');
    await user.type(screen.getByLabelText(/initial password/i), 'StrongPass123!');
    await user.selectOptions(screen.getByLabelText(/^role$/i), 'FINANCE');
    await user.click(screen.getByRole('button', { name: /create user/i }));

    await waitFor(() =>
      expect(provisionSpy).toHaveBeenCalledWith({
        fullName: 'Fin Lead',
        email: 'finlead@procureflow.test',
        password: 'StrongPass123!',
        role: 'FINANCE',
        managerId: null,
      }),
    );
    expect(await screen.findByText(/Created Finance account for finlead@procureflow.test/i)).toBeInTheDocument();
  });

  it('updates employee role and deactivates employee with confirmations', async () => {
    const user = userEvent.setup();
    const emp = sampleEmployee();
    vi.spyOn(adminService, 'getEmployee').mockResolvedValue(emp);
    vi.spyOn(adminService, 'listEmployees').mockResolvedValue([emp]);
    const roleSpy = vi.spyOn(adminService, 'updateUserRole').mockResolvedValue({
      ...emp,
      role: 'AUDITOR',
    });
    const deactivateSpy = vi
      .spyOn(adminService, 'deactivateEmployee')
      .mockResolvedValue(sampleEmployee({ active: false }));

    renderWithProviders(<AppRoutes />, {
      initialEntries: [`/admin/users/${emp.id}`],
      token: createTestJwt('ADMIN'),
    });

    expect(await screen.findByText('Alice Employee')).toBeInTheDocument();

    // Deactivate with confirmation
    await user.click(screen.getByRole('button', { name: /deactivate account/i }));
    await user.click(screen.getByRole('button', { name: /confirm deactivate/i }));
    await waitFor(() => expect(deactivateSpy).toHaveBeenCalledWith(emp.id));
    expect(await screen.findByText(/Account alice@procureflow.test has been deactivated/i)).toBeInTheDocument();

    // Change role with confirmation
    await user.selectOptions(screen.getByLabelText(/new role/i), 'AUDITOR');
    await user.click(screen.getByRole('button', { name: /^change role$/i }));
    await user.click(screen.getByRole('button', { name: /confirm role change/i }));
    await waitFor(() => expect(roleSpy).toHaveBeenCalledWith(emp.id, { role: 'AUDITOR' }));
  });

  it('validates, creates, and deactivates vendors', async () => {
    const user = userEvent.setup();
    const vendor = sampleVendor();
    const createVendorSpy = vi.spyOn(adminService, 'createVendor').mockResolvedValue(vendor);
    vi.spyOn(adminService, 'getVendor').mockResolvedValue(vendor);
    const deactivateVendorSpy = vi
      .spyOn(adminService, 'deactivateVendor')
      .mockResolvedValue(sampleVendor({ isActive: false }));

    renderWithProviders(<AppRoutes />, {
      initialEntries: ['/admin/vendors/new'],
      token: createTestJwt('ADMIN'),
    });

    await user.type(screen.getByLabelText(/company name/i), 'Apex Hardware');
    await user.type(screen.getByLabelText(/billing email/i), 'billing@apex.test');
    await user.type(screen.getByLabelText(/gstin/i), 'INVALID');
    await user.click(screen.getByRole('button', { name: /create vendor/i }));
    expect(await screen.findByText(/must be a valid 15-character gstin/i)).toBeInTheDocument();
    expect(createVendorSpy).not.toHaveBeenCalled();

    const gstinInput = screen.getByLabelText(/gstin/i);
    await user.clear(gstinInput);
    await user.type(gstinInput, '27AABCU9603R1ZM');
    await user.click(screen.getByRole('button', { name: /create vendor/i }));

    await waitFor(() => expect(createVendorSpy).toHaveBeenCalledTimes(1));
    expect(await screen.findByText(/Vendor Apex Hardware created/i)).toBeInTheDocument();

    const deactivateBtn = await screen.findByRole('button', { name: /^deactivate$/i });
    await user.click(deactivateBtn);
    await user.click(screen.getByRole('button', { name: /confirm deactivate/i }));
    await waitFor(() => expect(deactivateVendorSpy).toHaveBeenCalledWith(vendor.id));
    expect(await screen.findByText(/Vendor Apex Hardware deactivated/i)).toBeInTheDocument();
  });

  it('blocks non-admin roles from admin routes', async () => {
    renderWithProviders(<AppRoutes />, {
      initialEntries: ['/admin/users'],
      token: createTestJwt('FINANCE'),
    });
    expect(await screen.findByRole('heading', { name: /access restricted/i })).toBeInTheDocument();
  });

  it('edits an existing vendor', async () => {
    const user = userEvent.setup();
    const vendor = sampleVendor();
    vi.spyOn(adminService, 'getVendor').mockResolvedValue(vendor);
    const updateSpy = vi
      .spyOn(adminService, 'updateVendor')
      .mockResolvedValue(sampleVendor({ companyName: 'Apex Hardware Updated' }));

    renderWithProviders(<AppRoutes />, {
      initialEntries: [`/admin/vendors/${vendor.id}/edit`],
      token: createTestJwt('ADMIN'),
    });

    const companyInput = await screen.findByLabelText(/company name/i);
    await user.clear(companyInput);
    await user.type(companyInput, 'Apex Hardware Updated');
    await user.click(screen.getByRole('button', { name: /save changes/i }));

    await waitFor(() =>
      expect(updateSpy).toHaveBeenCalledWith(
        vendor.id,
        expect.objectContaining({
          companyName: 'Apex Hardware Updated',
          email: 'billing@apex.test',
        }),
      ),
    );
    expect(await screen.findByText(/Vendor updated\./i)).toBeInTheDocument();
  });

  it('updates user role by ID on UsersListPage', async () => {
    const user = userEvent.setup();
    const targetId = '99999999-9999-9999-9999-999999999999';
    vi.spyOn(adminService, 'listEmployees').mockResolvedValue([sampleEmployee()]);
    const roleSpy = vi.spyOn(adminService, 'updateUserRole').mockResolvedValue({
      id: targetId,
      fullName: 'Manager User',
      email: 'mgr@procureflow.test',
      role: 'MANAGER',
      managerId: null,
      active: true,
      createdAt: '2026-12-01T10:00:00Z',
      updatedAt: '2026-12-01T10:00:00Z',
    });

    renderWithProviders(<AppRoutes />, {
      initialEntries: ['/admin/users'],
      token: createTestJwt('ADMIN'),
    });

    await user.click(await screen.findByRole('button', { name: /update role by id/i }));
    await user.type(screen.getByLabelText(/user uuid/i), targetId);
    await user.selectOptions(screen.getByLabelText(/new role/i), 'MANAGER');
    await user.click(screen.getByRole('button', { name: /^update role$/i }));
    await user.click(screen.getByRole('button', { name: /confirm role change/i }));

    await waitFor(() => expect(roleSpy).toHaveBeenCalledWith(targetId, { role: 'MANAGER' }));
    expect(await screen.findByText(/Updated mgr@procureflow\.test to Manager\./i)).toBeInTheDocument();
  });

  it('displays API errors during user provisioning and vendor management', async () => {
    const user = userEvent.setup();
    vi.spyOn(adminService, 'listEmployees').mockResolvedValue([]);
    vi.spyOn(adminService, 'provisionUser').mockRejectedValue(
      new ApiError(409, 'Conflict', 'Email already registered'),
    );

    renderWithProviders(<AppRoutes />, {
      initialEntries: ['/admin/users/new'],
      token: createTestJwt('ADMIN'),
    });

    await user.type(screen.getByLabelText(/full name/i), 'Dup User');
    await user.type(screen.getByLabelText(/corporate email/i), 'dup@procureflow.test');
    await user.type(screen.getByLabelText(/initial password/i), 'StrongPass123!');
    await user.click(screen.getByRole('button', { name: /create user/i }));

    expect(await screen.findByRole('alert')).toHaveTextContent('Email already registered');
  });
});
