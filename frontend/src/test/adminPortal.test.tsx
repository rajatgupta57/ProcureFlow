import { screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { AppRoutes } from '../routes/AppRoutes';
import { adminService } from '../services/adminService';
import { ApiError } from '../services/apiClient';
import type { UserResponse } from '../types/admin';
import type { VendorResponse } from '../types/finance';
import { createTestJwt, renderWithProviders } from './testUtils';

const sampleUser = (overrides?: Partial<UserResponse>): UserResponse => ({
  id: '22222222-2222-2222-2222-222222222222',
  fullName: 'Alice Employee',
  email: 'alice@procureflow.test',
  role: 'EMPLOYEE',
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
    vi.spyOn(adminService, 'listUsers').mockResolvedValue({
      content: [],
      page: 0,
      size: 20,
      totalElements: 0,
      totalPages: 0,
      last: true,
    });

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
    const emp = sampleUser();
    vi.spyOn(adminService, 'getUser').mockResolvedValue(emp);
    vi.spyOn(adminService, 'listUsers').mockResolvedValue({
      content: [emp],
      page: 0,
      size: 20,
      totalElements: 1,
      totalPages: 1,
      last: true,
    });
    const roleSpy = vi.spyOn(adminService, 'updateUserRole').mockResolvedValue({
      ...emp,
      role: 'AUDITOR',
    });
    const deactivateSpy = vi
      .spyOn(adminService, 'deactivateUser')
      .mockResolvedValue({ ...emp, active: false });

    renderWithProviders(<AppRoutes />, {
      initialEntries: [`/admin/users/${emp.id}`],
      token: createTestJwt('ADMIN'),
    });

    expect(await screen.findByText('Alice Employee')).toBeInTheDocument();
    expect(screen.getByLabelText(/new role/i)).toHaveValue('EMPLOYEE');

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

  it('updates user role via quick selector on UsersListPage', async () => {
    const user = userEvent.setup();
    const targetUser = sampleUser({ id: '99999999-9999-9999-9999-999999999999', fullName: 'Manager User', email: 'mgr@procureflow.test' });
    const targetId = targetUser.id;
    vi.spyOn(adminService, 'listUsers').mockResolvedValue({
      content: [targetUser],
      page: 0,
      size: 20,
      totalElements: 1,
      totalPages: 1,
      last: true,
    });
    const roleSpy = vi.spyOn(adminService, 'updateUserRole').mockResolvedValue({
      ...targetUser,
      role: 'MANAGER',
    });

    renderWithProviders(<AppRoutes />, {
      initialEntries: ['/admin/users'],
      token: createTestJwt('ADMIN'),
    });

    await user.click(await screen.findByRole('button', { name: /quick role update/i }));
    await user.selectOptions(screen.getByLabelText(/select user/i), targetId);
    await user.selectOptions(screen.getByLabelText(/new role/i), 'MANAGER');
    await user.click(screen.getByRole('button', { name: /^update role$/i }));
    await user.click(screen.getByRole('button', { name: /confirm role change/i }));

    await waitFor(() => expect(roleSpy).toHaveBeenCalledWith(targetId, { role: 'MANAGER' }));
    expect(await screen.findByText(/Updated mgr@procureflow\.test to Manager\./i)).toBeInTheDocument();
  });

  it('displays API errors during user provisioning and vendor management', async () => {
    const user = userEvent.setup();
    vi.spyOn(adminService, 'listUsers').mockResolvedValue({
      content: [],
      page: 0,
      size: 20,
      totalElements: 0,
      totalPages: 0,
      last: true,
    });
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

  it('lists all five roles with filters, server-side pagination, and navigation to user details', async () => {
    const user = userEvent.setup();
    const usersList = [
      sampleUser({ id: '10000000-0000-0000-0000-000000000001', fullName: 'Emp One', email: 'e1@procureflow.test', role: 'EMPLOYEE' }),
      sampleUser({ id: '10000000-0000-0000-0000-000000000002', fullName: 'Mgr One', email: 'm1@procureflow.test', role: 'MANAGER' }),
      sampleUser({ id: '10000000-0000-0000-0000-000000000003', fullName: 'Fin One', email: 'f1@procureflow.test', role: 'FINANCE' }),
      sampleUser({ id: '10000000-0000-0000-0000-000000000004', fullName: 'Aud One', email: 'a1@procureflow.test', role: 'AUDITOR' }),
      sampleUser({ id: '10000000-0000-0000-0000-000000000005', fullName: 'Adm One', email: 'ad1@procureflow.test', role: 'ADMIN' }),
    ];
    const listSpy = vi.spyOn(adminService, 'listUsers').mockResolvedValue({
      content: usersList,
      page: 0,
      size: 20,
      totalElements: 25,
      totalPages: 2,
      last: false,
    });
    const getUserSpy = vi.spyOn(adminService, 'getUser').mockResolvedValue(usersList[2]);

    renderWithProviders(<AppRoutes />, {
      initialEntries: ['/admin/users'],
      token: createTestJwt('ADMIN'),
    });

    expect(await screen.findByText('Emp One')).toBeInTheDocument();
    expect(screen.getByText('Mgr One')).toBeInTheDocument();
    expect(screen.getByText('Fin One')).toBeInTheDocument();
    expect(screen.getByText('Aud One')).toBeInTheDocument();
    expect(screen.getByText('Adm One')).toBeInTheDocument();

    // Server-side pagination Next -> page 1
    await user.click(screen.getByRole('button', { name: /^next$/i }));
    await waitFor(() =>
      expect(listSpy).toHaveBeenCalledWith({
        role: undefined,
        active: undefined,
        search: undefined,
        page: 1,
        size: 20,
      }),
    );

    // Filter changes reset page to 0
    await user.selectOptions(screen.getByLabelText(/^role$/i), 'FINANCE');
    await waitFor(() =>
      expect(listSpy).toHaveBeenCalledWith({
        role: 'FINANCE',
        active: undefined,
        search: undefined,
        page: 0,
        size: 20,
      }),
    );

    await user.selectOptions(screen.getByLabelText(/^status$/i), 'false');
    await waitFor(() =>
      expect(listSpy).toHaveBeenCalledWith({
        role: 'FINANCE',
        active: false,
        search: undefined,
        page: 0,
        size: 20,
      }),
    );

    await user.type(screen.getByLabelText(/^search$/i), 'Fin');
    await waitFor(() =>
      expect(listSpy).toHaveBeenCalledWith({
        role: 'FINANCE',
        active: false,
        search: 'Fin',
        page: 0,
        size: 20,
      }),
    );

    // Navigate to user details
    await user.click(screen.getByRole('link', { name: 'Fin One' }));
    await waitFor(() => expect(getUserSpy).toHaveBeenCalledWith(usersList[2].id));
    expect(await screen.findByRole('heading', { name: 'Fin One' })).toBeInTheDocument();
  });

  it('allows profile edit, manager lookup, and account reactivation for non-EMPLOYEE accounts', async () => {
    const user = userEvent.setup();
    const mgr = sampleUser({
      id: '77777777-7777-7777-7777-777777777777',
      fullName: 'Active Manager',
      email: 'mgr.active@procureflow.test',
      role: 'MANAGER',
    });
    const inactiveFinance = sampleUser({
      id: '55555555-5555-5555-5555-555555555555',
      fullName: 'Inactive Finance',
      email: 'fin.off@procureflow.test',
      role: 'FINANCE',
      active: false,
    });
    vi.spyOn(adminService, 'getUser').mockResolvedValue(inactiveFinance);
    vi.spyOn(adminService, 'listActiveManagers').mockResolvedValue([mgr]);
    const updateSpy = vi.spyOn(adminService, 'updateUser').mockResolvedValue({
      ...inactiveFinance,
      fullName: 'Updated Finance',
      managerId: mgr.id,
    });
    const reactivateSpy = vi.spyOn(adminService, 'reactivateUser').mockResolvedValue({
      ...inactiveFinance,
      fullName: 'Updated Finance',
      managerId: mgr.id,
      active: true,
    });

    renderWithProviders(<AppRoutes />, {
      initialEntries: [`/admin/users/${inactiveFinance.id}`],
      token: createTestJwt('ADMIN'),
    });

    expect(await screen.findByRole('heading', { name: 'Inactive Finance' })).toBeInTheDocument();
    expect(screen.getAllByText('Inactive').length).toBeGreaterThanOrEqual(1);
    expect(screen.getByLabelText(/new role/i)).toHaveValue('FINANCE');

    await user.clear(screen.getByLabelText(/full name/i));
    await user.type(screen.getByLabelText(/full name/i), 'Updated Finance');
    await user.selectOptions(screen.getByLabelText(/assigned manager/i), mgr.id);
    await user.click(screen.getByRole('button', { name: /save profile/i }));
    await waitFor(() =>
      expect(updateSpy).toHaveBeenCalledWith(inactiveFinance.id, {
        fullName: 'Updated Finance',
        email: inactiveFinance.email,
        managerId: mgr.id,
      }),
    );

    await user.click(screen.getByRole('button', { name: /reactivate account/i }));
    await user.click(screen.getByRole('button', { name: /confirm reactivate/i }));
    await waitFor(() => expect(reactivateSpy).toHaveBeenCalledWith(inactiveFinance.id));
    expect(await screen.findByText(/has been reactivated/i)).toBeInTheDocument();
  });

  it('handles directory error retry, empty directory, and 404 user details', async () => {
    const user = userEvent.setup();
    const listSpy = vi
      .spyOn(adminService, 'listUsers')
      .mockRejectedValueOnce(new ApiError(500, 'Server Error', 'Directory unavailable'))
      .mockResolvedValueOnce({
        content: [],
        page: 0,
        size: 20,
        totalElements: 0,
        totalPages: 0,
        last: true,
      });

    renderWithProviders(<AppRoutes />, {
      initialEntries: ['/admin/users'],
      token: createTestJwt('ADMIN'),
    });

    expect(await screen.findByText('Directory unavailable')).toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: /retry/i }));
    await waitFor(() => expect(listSpy).toHaveBeenCalledTimes(2));
    expect(await screen.findByText('No users found')).toBeInTheDocument();

    const missingId = '88888888-8888-8888-8888-888888888888';
    vi.spyOn(adminService, 'getUser').mockRejectedValue(
      new ApiError(404, 'Employee Not Found', `Employee not found: ${missingId}`),
    );
    renderWithProviders(<AppRoutes />, {
      initialEntries: [`/admin/users/${missingId}`],
      token: createTestJwt('ADMIN'),
    });
    expect(await screen.findByText('Unable to load user')).toBeInTheDocument();
    expect(screen.getByText(`Employee not found: ${missingId}`)).toBeInTheDocument();
  });

  it('loads system settings, validates rounding tolerance, handles update and API failure, and blocks non-admin', async () => {
    const user = userEvent.setup();
    vi.spyOn(adminService, 'listSettings')
      .mockResolvedValueOnce([
        {
          key: 'INVOICE_ROUNDING_TOLERANCE_INR',
          valueType: 'DECIMAL_INR',
          value: '0.50',
          numericValue: 0.5,
          description: 'Maximum allowed INR rounding tolerance.',
          updatedBy: null,
          createdAt: '2026-12-01T10:00:00Z',
          updatedAt: '2026-12-01T10:00:00Z',
        },
      ])
      .mockResolvedValueOnce([
        {
          key: 'INVOICE_ROUNDING_TOLERANCE_INR',
          valueType: 'DECIMAL_INR',
          value: '1.25',
          numericValue: 1.25,
          description: 'Maximum allowed INR rounding tolerance.',
          updatedBy: '11111111-1111-1111-1111-111111111111',
          createdAt: '2026-12-01T10:00:00Z',
          updatedAt: '2026-12-04T10:00:00Z',
        },
      ]);

    const updateSpy = vi
      .spyOn(adminService, 'updateSetting')
      .mockRejectedValueOnce(new ApiError(400, 'Invalid System Setting', 'Server rejected value'))
      .mockResolvedValueOnce({
        key: 'INVOICE_ROUNDING_TOLERANCE_INR',
        valueType: 'DECIMAL_INR',
        value: '1.25',
        numericValue: 1.25,
        description: 'Maximum allowed INR rounding tolerance.',
        updatedBy: '11111111-1111-1111-1111-111111111111',
        createdAt: '2026-12-01T10:00:00Z',
        updatedAt: '2026-12-04T10:00:00Z',
      });

    renderWithProviders(<AppRoutes />, {
      initialEntries: ['/admin/settings'],
      token: createTestJwt('ADMIN'),
    });

    expect(await screen.findByText('INVOICE_ROUNDING_TOLERANCE_INR')).toBeInTheDocument();
    expect(screen.getByText('Current: ₹0.50')).toBeInTheDocument();

    const input = screen.getByLabelText(/INR Rounding Tolerance/i) as HTMLInputElement;
    expect(input.value).toBe('0.50');

    // Client-side validation rejects out-of-range value
    await user.clear(input);
    await user.type(input, '12.50');
    await user.click(screen.getByRole('button', { name: /save setting/i }));
    expect(await screen.findByText(/between 0\.00 and 10\.00 INR/i)).toBeInTheDocument();
    expect(updateSpy).not.toHaveBeenCalled();

    // API failure keeps current persisted value intact
    await user.clear(input);
    await user.type(input, '1.25');
    await user.click(screen.getByRole('button', { name: /save setting/i }));
    expect(await screen.findByText('Server rejected value')).toBeInTheDocument();
    expect(screen.getByText('Current: ₹0.50')).toBeInTheDocument();

    // Valid update refreshes displayed value
    await user.click(screen.getByRole('button', { name: /save setting/i }));
    await waitFor(() =>
      expect(updateSpy).toHaveBeenCalledWith('INVOICE_ROUNDING_TOLERANCE_INR', { value: '1.25' }),
    );
    expect(await screen.findByText(/Updated INVOICE_ROUNDING_TOLERANCE_INR to ₹1\.25/i)).toBeInTheDocument();
    expect(screen.getByText('Current: ₹1.25')).toBeInTheDocument();
  });

  it('blocks non-admin roles from accessing system settings', async () => {
    renderWithProviders(<AppRoutes />, {
      initialEntries: ['/admin/settings'],
      token: createTestJwt('FINANCE'),
    });
    expect(await screen.findByRole('heading', { name: /access restricted/i })).toBeInTheDocument();
  });

  it('paginates VendorsListPage using server-side searchVendors', async () => {
    const user = userEvent.setup();
    const searchSpy = vi.spyOn(adminService, 'searchVendors').mockResolvedValue({
      content: [sampleVendor()],
      page: 0,
      size: 10,
      totalElements: 15,
      totalPages: 2,
      last: false,
    });

    renderWithProviders(<AppRoutes />, {
      initialEntries: ['/admin/vendors'],
      token: createTestJwt('ADMIN'),
    });

    expect(await screen.findByText('Apex Hardware')).toBeInTheDocument();
    expect(screen.getByText(/Page 1 of 2 \(15 total\)/i)).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: /^next$/i }));
    await waitFor(() =>
      expect(searchSpy).toHaveBeenCalledWith(
        expect.objectContaining({ page: 1, size: 10 }),
      ),
    );
  });
});
