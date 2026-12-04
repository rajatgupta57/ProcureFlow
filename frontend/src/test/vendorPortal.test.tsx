import { screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { AxiosHeaders, type AxiosAdapter } from 'axios';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { AppRoutes } from '../routes/AppRoutes';
import { ApiError, configureApiAuth, publicApiClient } from '../services/apiClient';
import { vendorUploadService } from '../services/vendorUploadService';
import type { InvoiceResponse } from '../types/vendorUpload';
import { createTestJwt, renderWithProviders } from './testUtils';

const VALID_TOKEN = 'A'.repeat(43);
const PO_ID = '55555555-5555-5555-5555-555555555555';

const sampleUploadedInvoice = (invoiceNumber: string): InvoiceResponse => ({
  id: `id-${invoiceNumber}`,
  invoiceNumber,
  purchaseOrderId: PO_ID,
  vendorId: '33333333-3333-3333-3333-333333333333',
  vendorName: 'Acme Supplies',
  invoiceDate: '2026-12-01',
  dueDate: '2026-12-31',
  invoiceAmount: 500,
  taxAmount: 0,
  currency: 'INR',
  fileName: `${invoiceNumber}.pdf`,
  fileSizeBytes: 256,
  status: 'RECEIVED',
  createdAt: '2026-12-01T10:00:00Z',
  updatedAt: '2026-12-01T10:00:00Z',
});

describe('Public Vendor Portal', () => {
  beforeEach(() => {
    vi.restoreAllMocks();
  });

  it('displays PO metadata and empty prior invoices state without requiring login', async () => {
    vi.spyOn(vendorUploadService, 'validateLink').mockResolvedValue({
      purchaseOrderId: PO_ID,
      status: 'ACTIVE',
      expiresAt: '2026-12-31T00:00:00Z',
      poNumber: 'PO-2026-000042',
      vendorName: 'Acme Supplies',
      poTotalAmount: 1500,
      priorInvoices: [],
    });

    renderWithProviders(<AppRoutes />, {
      initialEntries: [`/vendor-upload/${VALID_TOKEN}`],
    });

    expect(await screen.findByRole('heading', { name: /submit vendor invoice/i })).toBeInTheDocument();
    expect(screen.getByText('PO-2026-000042')).toBeInTheDocument();
    expect(screen.getByText('Acme Supplies')).toBeInTheDocument();
    expect(screen.getByText(/1,500\.00/)).toBeInTheDocument();
    expect(screen.getByText(PO_ID)).toBeInTheDocument();
    expect(screen.getByText('No prior invoices submitted')).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: /sign out/i })).not.toBeInTheDocument();
  });

  it('hides upload form and shows unavailable message for invalid, expired, revoked, or closed links', async () => {
    vi.spyOn(vendorUploadService, 'validateLink').mockRejectedValue(
      new ApiError(400, 'Bad Request', 'This upload link is invalid or unavailable'),
    );

    renderWithProviders(<AppRoutes />, {
      initialEntries: [`/vendor-upload/${VALID_TOKEN}`],
    });

    expect(await screen.findByRole('heading', { name: /upload link unavailable/i })).toBeInTheDocument();
    expect(screen.getByText(/this upload link is invalid or unavailable/i)).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: /submit invoice/i })).not.toBeInTheDocument();
  });

  it('validates PDF file and supports multiple sequential invoice submissions on reusable link', async () => {
    const user = userEvent.setup();
    vi.spyOn(vendorUploadService, 'validateLink').mockResolvedValue({
      purchaseOrderId: PO_ID,
      status: 'ACTIVE',
      expiresAt: '2026-12-31T00:00:00Z',
    });
    const uploadSpy = vi
      .spyOn(vendorUploadService, 'uploadInvoice')
      .mockResolvedValueOnce(sampleUploadedInvoice('V-INV-001'))
      .mockResolvedValueOnce(sampleUploadedInvoice('V-INV-002'));

    renderWithProviders(<AppRoutes />, {
      initialEntries: [`/vendor-upload/${VALID_TOKEN}`],
    });

    await screen.findByRole('heading', { name: /submit vendor invoice/i });

    // Submit first invoice
    await user.type(screen.getByLabelText(/invoice number/i), 'V-INV-001');
    const amountInput = screen.getByLabelText(/invoice amount/i);
    await user.clear(amountInput);
    await user.type(amountInput, '500');

    const pdf1 = new File(['%PDF-1.4 test'], 'V-INV-001.pdf', { type: 'application/pdf' });
    await user.upload(screen.getByLabelText(/invoice pdf document/i), pdf1);
    await user.click(screen.getByRole('button', { name: /submit invoice/i }));

    await waitFor(() => expect(uploadSpy).toHaveBeenCalledTimes(1));
    expect(await screen.findByText(/Invoice V-INV-001 uploaded successfully/i)).toBeInTheDocument();
    expect(screen.getByText('Submitted in This Session')).toBeInTheDocument();

    // Submit second invoice using same reusable link
    await user.type(screen.getByLabelText(/invoice number/i), 'V-INV-002');
    const amountInput2 = screen.getByLabelText(/invoice amount/i);
    await user.clear(amountInput2);
    await user.type(amountInput2, '500');
    const pdf2 = new File(['%PDF-1.4 test2'], 'V-INV-002.pdf', { type: 'application/pdf' });
    await user.upload(screen.getByLabelText(/invoice pdf document/i), pdf2);
    await user.click(screen.getByRole('button', { name: /submit invoice/i }));

    await waitFor(() => expect(uploadSpy).toHaveBeenCalledTimes(2));
    expect(await screen.findByText(/Invoice V-INV-002 uploaded successfully/i)).toBeInTheDocument();
  });

  it('displays backend upload errors cleanly', async () => {
    const user = userEvent.setup();
    vi.spyOn(vendorUploadService, 'validateLink').mockResolvedValue({
      purchaseOrderId: PO_ID,
      status: 'ACTIVE',
      expiresAt: '2026-12-31T00:00:00Z',
    });
    vi.spyOn(vendorUploadService, 'uploadInvoice').mockRejectedValue(
      new ApiError(400, 'Bad Request', 'Invoice number already exists for this vendor'),
    );

    renderWithProviders(<AppRoutes />, {
      initialEntries: [`/vendor-upload/${VALID_TOKEN}`],
    });

    await screen.findByRole('heading', { name: /submit vendor invoice/i });
    await user.type(screen.getByLabelText(/invoice number/i), 'DUP-001');
    const amt = screen.getByLabelText(/invoice amount/i);
    await user.clear(amt);
    await user.type(amt, '100');
    const pdf = new File(['%PDF-1.4 dup'], 'dup.pdf', { type: 'application/pdf' });
    await user.upload(screen.getByLabelText(/invoice pdf document/i), pdf);
    await user.click(screen.getByRole('button', { name: /submit invoice/i }));

    expect(await screen.findByRole('alert')).toHaveTextContent(
      'Invoice number already exists for this vendor',
    );
  });

  it('never attaches authenticated JWT to public vendor requests', async () => {
    configureApiAuth(() => createTestJwt('FINANCE'), () => {});

    let capturedAuth: unknown;
    const mockAdapter: AxiosAdapter = async (config) => {
      capturedAuth = config.headers.Authorization;
      return {
        data: { purchaseOrderId: PO_ID, status: 'ACTIVE', expiresAt: '2026-12-31T00:00:00Z' },
        status: 200,
        statusText: 'OK',
        headers: new AxiosHeaders(),
        config,
      };
    };

    await publicApiClient.get(`/api/v1/vendor-upload/${VALID_TOKEN}`, { adapter: mockAdapter });
    expect(capturedAuth).toBeUndefined();
  });

  it('rejects invalid PDF files, supports file removal, and validates dueDate >= invoiceDate', async () => {
    const user = userEvent.setup({ applyAccept: false });
    vi.spyOn(vendorUploadService, 'validateLink').mockResolvedValue({
      purchaseOrderId: PO_ID,
      status: 'ACTIVE',
      expiresAt: '2026-12-31T00:00:00Z',
    });
    const uploadSpy = vi.spyOn(vendorUploadService, 'uploadInvoice');

    renderWithProviders(<AppRoutes />, {
      initialEntries: [`/vendor-upload/${VALID_TOKEN}`],
    });

    await screen.findByRole('heading', { name: /submit vendor invoice/i });

    // Non-PDF file rejected
    const badFile = new File(['plain'], 'readme.txt', { type: 'text/plain' });
    await user.upload(screen.getByLabelText(/invoice pdf document/i), badFile);
    expect(await screen.findByText(/only pdf files \(\.pdf\) are accepted/i)).toBeInTheDocument();

    // Valid PDF selected then removed
    const validPdf = new File(['%PDF-1.4 ok'], 'ok.pdf', { type: 'application/pdf' });
    await user.upload(screen.getByLabelText(/invoice pdf document/i), validPdf);
    expect(await screen.findByText('ok.pdf')).toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: /remove selected file/i }));
    expect(screen.queryByText('ok.pdf')).not.toBeInTheDocument();

    // Due date earlier than invoice date
    await user.type(screen.getByLabelText(/invoice number/i), 'V-INV-DATE');
    const invoiceDate = screen.getByLabelText(/invoice date/i);
    const dueDate = screen.getByLabelText(/due date/i);
    await user.clear(invoiceDate);
    await user.type(invoiceDate, '2026-12-15');
    await user.clear(dueDate);
    await user.type(dueDate, '2026-12-10');
    const amt = screen.getByLabelText(/invoice amount/i);
    await user.clear(amt);
    await user.type(amt, '100');
    await user.upload(screen.getByLabelText(/invoice pdf document/i), validPdf);

    await user.click(screen.getByRole('button', { name: /submit invoice/i }));
    expect(await screen.findByText(/due date cannot be before invoice date/i)).toBeInTheDocument();
    expect(uploadSpy).not.toHaveBeenCalled();
  });

  it('omits taxAmount as undefined when left blank', async () => {
    const user = userEvent.setup();
    vi.spyOn(vendorUploadService, 'validateLink').mockResolvedValue({
      purchaseOrderId: PO_ID,
      status: 'ACTIVE',
      expiresAt: '2026-12-31T00:00:00Z',
    });
    const uploadSpy = vi
      .spyOn(vendorUploadService, 'uploadInvoice')
      .mockResolvedValue(sampleUploadedInvoice('V-NO-TAX'));

    renderWithProviders(<AppRoutes />, {
      initialEntries: [`/vendor-upload/${VALID_TOKEN}`],
    });

    await screen.findByRole('heading', { name: /submit vendor invoice/i });
    await user.type(screen.getByLabelText(/invoice number/i), 'V-NO-TAX');
    const amt = screen.getByLabelText(/invoice amount/i);
    await user.clear(amt);
    await user.type(amt, '300');
    const pdf = new File(['%PDF-1.4 ok'], 'no-tax.pdf', { type: 'application/pdf' });
    await user.upload(screen.getByLabelText(/invoice pdf document/i), pdf);
    await user.click(screen.getByRole('button', { name: /submit invoice/i }));

    await waitFor(() =>
      expect(uploadSpy).toHaveBeenCalledWith(
        VALID_TOKEN,
        expect.objectContaining({
          invoiceNumber: 'V-NO-TAX',
          invoiceAmount: 300,
          taxAmount: undefined,
        }),
        pdf,
        expect.any(Function),
      ),
    );
  });

  it('renders prior invoice summaries and refreshes metadata after upload', async () => {
    const user = userEvent.setup();
    const validateSpy = vi
      .spyOn(vendorUploadService, 'validateLink')
      .mockResolvedValueOnce({
        purchaseOrderId: PO_ID,
        status: 'ACTIVE',
        expiresAt: '2026-12-31T00:00:00Z',
        poNumber: 'PO-2026-000042',
        vendorName: 'Acme Supplies',
        poTotalAmount: 2000,
        priorInvoices: [
          {
            invoiceNumber: 'INV-PRIOR-01',
            invoiceDate: '2026-12-01',
            invoiceAmount: 800,
            status: 'VERIFIED',
          },
        ],
      })
      .mockResolvedValueOnce({
        purchaseOrderId: PO_ID,
        status: 'ACTIVE',
        expiresAt: '2026-12-31T00:00:00Z',
        poNumber: 'PO-2026-000042',
        vendorName: 'Acme Supplies',
        poTotalAmount: 2000,
        priorInvoices: [
          {
            invoiceNumber: 'INV-NEW-02',
            invoiceDate: '2026-12-02',
            invoiceAmount: 400,
            status: 'RECEIVED',
          },
          {
            invoiceNumber: 'INV-PRIOR-01',
            invoiceDate: '2026-12-01',
            invoiceAmount: 800,
            status: 'VERIFIED',
          },
        ],
      });
    vi.spyOn(vendorUploadService, 'uploadInvoice').mockResolvedValue(sampleUploadedInvoice('INV-NEW-02'));

    renderWithProviders(<AppRoutes />, {
      initialEntries: [`/vendor-upload/${VALID_TOKEN}`],
    });

    expect(await screen.findByText('INV-PRIOR-01')).toBeInTheDocument();
    expect(screen.getByText('Verified')).toBeInTheDocument();

    await user.type(screen.getByLabelText(/invoice number/i), 'INV-NEW-02');
    const amt = screen.getByLabelText(/invoice amount/i);
    await user.clear(amt);
    await user.type(amt, '400');
    const pdf = new File(['%PDF-1.4 new'], 'new.pdf', { type: 'application/pdf' });
    await user.upload(screen.getByLabelText(/invoice pdf document/i), pdf);
    await user.click(screen.getByRole('button', { name: /submit invoice/i }));

    await waitFor(() => expect(validateSpy).toHaveBeenCalledTimes(2));
    expect(await screen.findAllByText('INV-NEW-02')).not.toHaveLength(0);
    expect(screen.getAllByText('Received').length).toBeGreaterThanOrEqual(1);
  });
});
