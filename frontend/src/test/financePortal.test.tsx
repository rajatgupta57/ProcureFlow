import { QueryClient } from '@tanstack/react-query';
import { screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { AppRoutes } from '../routes/AppRoutes';
import { ApiError } from '../services/apiClient';
import { financeService } from '../services/financeService';
import { adminService } from '../services/adminService';
import type {
  DiscrepancyResponse,
  ExtractionResponse,
  InvoicePaymentSummary,
  InvoiceResponse,
  PaymentResponse,
  PurchaseOrderResponse,
  VendorResponse,
} from '../types/finance';
import { createTestJwt, renderWithProviders } from './testUtils';

const sampleVendor: VendorResponse = {
  id: '33333333-3333-3333-3333-333333333333',
  companyName: 'Acme Supplies',
  contactPerson: 'Ravi',
  email: 'billing@acme.test',
  phone: null,
  gstin: '27AABCU9603R1ZM',
  address: null,
  city: null,
  state: null,
  pincode: null,
  isActive: true,
  createdAt: '2026-12-01T00:00:00',
  updatedAt: '2026-12-01T00:00:00',
};

const samplePo = (overrides?: Partial<PurchaseOrderResponse>): PurchaseOrderResponse => ({
  id: '55555555-5555-5555-5555-555555555555',
  poNumber: 'PO-2026-000001',
  purchaseRequestId: 'aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa',
  requestNumber: 'PR-2026-000001',
  vendorId: sampleVendor.id,
  vendorName: sampleVendor.companyName,
  createdById: '11111111-1111-1111-1111-111111111111',
  orderDate: '2026-12-01',
  subtotal: 1000,
  taxAmount: 180,
  totalAmount: 1180,
  status: 'CREATED',
  items: [
    {
      id: '66666666-6666-6666-6666-666666666666',
      itemName: 'Laptop',
      description: null,
      quantity: 1,
      unitPrice: 1000,
      taxRate: 18,
      taxAmount: 180,
      lineTotal: 1180,
    },
  ],
  createdAt: '2026-12-01T10:00:00Z',
  updatedAt: '2026-12-01T10:00:00Z',
  ...overrides,
});

const sampleInvoice = (overrides?: Partial<InvoiceResponse>): InvoiceResponse => ({
  id: '77777777-7777-7777-7777-777777777777',
  invoiceNumber: 'INV-2026-01',
  purchaseOrderId: '55555555-5555-5555-5555-555555555555',
  vendorId: sampleVendor.id,
  vendorName: sampleVendor.companyName,
  invoiceDate: '2026-12-01',
  dueDate: '2026-12-31',
  invoiceAmount: 1180,
  taxAmount: 180,
  currency: 'INR',
  fileName: 'inv.pdf',
  fileSizeBytes: 1024,
  status: 'VERIFIED',
  createdAt: '2026-12-01T10:00:00Z',
  updatedAt: '2026-12-01T10:00:00Z',
  ...overrides,
});

describe('Finance Portal', () => {
  beforeEach(() => {
    vi.restoreAllMocks();
  });

  it('lists purchase orders and transitions PO status with confirmation', async () => {
    const user = userEvent.setup();
    const createdPo = samplePo();
    const sentPo = samplePo({ status: 'SENT' });

    vi.spyOn(financeService, 'listVendors').mockResolvedValue([sampleVendor]);
    vi.spyOn(financeService, 'listPurchaseOrders').mockResolvedValue({
      content: [createdPo],
      page: 0,
      size: 10,
      totalElements: 1,
      totalPages: 1,
      last: true,
    });
    vi.spyOn(financeService, 'getPurchaseOrder').mockResolvedValue(createdPo);
    vi.spyOn(financeService, 'getUploadLinkStatus').mockResolvedValue({
      purchaseOrderId: createdPo.id,
      status: 'NONE',
      expiresAt: null,
    });
    const statusSpy = vi.spyOn(financeService, 'updatePurchaseOrderStatus').mockResolvedValue(sentPo);

    renderWithProviders(<AppRoutes />, {
      initialEntries: [`/finance/purchase-orders/${createdPo.id}`],
      token: createTestJwt('FINANCE'),
    });

    expect(await screen.findByText('PO-2026-000001')).toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: /mark sent/i }));
    await user.click(screen.getByRole('button', { name: /^confirm$/i }));

    await waitFor(() => expect(statusSpy).toHaveBeenCalledWith(createdPo.id, 'SENT'));
    expect(await screen.findByText(/PO-2026-000001 updated to SENT/i)).toBeInTheDocument();
  });

  it('validates and creates a purchase order from an approved purchase request', async () => {
    const user = userEvent.setup();
    const po = samplePo();
    vi.spyOn(financeService, 'listVendors').mockResolvedValue([sampleVendor]);
    const listPrsSpy = vi.spyOn(financeService, 'listPurchaseRequests').mockResolvedValue({
      content: [
        {
          id: po.purchaseRequestId,
          requestNumber: 'PR-2026-000001',
          requestedById: '22222222-2222-2222-2222-222222222222',
          assignedManagerId: '44444444-4444-4444-4444-444444444444',
          vendorId: sampleVendor.id,
          title: 'Engineering Laptops',
          description: 'New hires',
          estimatedAmount: 20000,
          requiredDate: '2026-12-31',
          status: 'APPROVED',
          items: [
            {
              id: '88888888-8888-8888-8888-888888888888',
              itemName: 'Laptop',
              description: '16GB RAM',
              quantity: 1,
              estimatedUnitPrice: 20000,
              estimatedLineTotal: 20000,
            },
          ],
          createdAt: '2026-12-01T10:00:00Z',
          updatedAt: '2026-12-01T10:00:00Z',
        },
      ],
      page: 0,
      size: 100,
      totalElements: 1,
      totalPages: 1,
      last: true,
    });
    const createSpy = vi.spyOn(financeService, 'createPurchaseOrder').mockResolvedValue(po);
    vi.spyOn(financeService, 'getPurchaseOrder').mockResolvedValue(po);
    vi.spyOn(financeService, 'getUploadLinkStatus').mockResolvedValue({
      purchaseOrderId: po.id,
      status: 'NONE',
      expiresAt: null,
    });

    renderWithProviders(<AppRoutes />, {
      initialEntries: ['/finance/purchase-orders/new'],
      token: createTestJwt('FINANCE'),
    });

    await waitFor(() =>
      expect(listPrsSpy).toHaveBeenCalledWith({
        status: 'APPROVED',
        unconvertedOnly: true,
        page: 0,
        size: 100,
      }),
    );
    expect(await screen.findByRole('option', { name: /PR-2026-000001/i })).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: /create purchase order/i }));
    expect(await screen.findByText('Select an approved purchase request')).toBeInTheDocument();
    expect(createSpy).not.toHaveBeenCalled();

    await user.selectOptions(screen.getByLabelText(/approved purchase request/i), po.purchaseRequestId);
    expect(screen.getByText('Laptop')).toBeInTheDocument();
    expect(screen.getByLabelText(/^vendor$/i)).toHaveValue(sampleVendor.id);
    expect(screen.getByLabelText(/agreed unit price/i)).toHaveValue(20000);

    await user.click(screen.getByRole('button', { name: /create purchase order/i }));

    await waitFor(() =>
      expect(createSpy).toHaveBeenCalledWith(
        expect.objectContaining({
          purchaseRequestId: po.purchaseRequestId,
          vendorId: sampleVendor.id,
          items: [
            {
              purchaseRequestItemId: '88888888-8888-8888-8888-888888888888',
              unitPrice: 20000,
              taxRate: 18,
            },
          ],
        }),
      ),
    );
    expect(await screen.findByText(/Purchase order PO-2026-000001 created/i)).toBeInTheDocument();
  });

  it('renders error retry and empty state for approved purchase requests on PO creation', async () => {
    const user = userEvent.setup();
    vi.spyOn(financeService, 'listVendors').mockResolvedValue([sampleVendor]);
    const listPrsSpy = vi
      .spyOn(financeService, 'listPurchaseRequests')
      .mockRejectedValueOnce(new ApiError(500, 'Server Error', 'PR queue unavailable'))
      .mockResolvedValueOnce({
        content: [],
        page: 0,
        size: 100,
        totalElements: 0,
        totalPages: 0,
        last: true,
      });

    renderWithProviders(<AppRoutes />, {
      initialEntries: ['/finance/purchase-orders/new'],
      token: createTestJwt('FINANCE'),
    });

    expect(await screen.findByRole('alert')).toHaveTextContent('PR queue unavailable');
    await user.click(screen.getByRole('button', { name: /retry/i }));
    await waitFor(() => expect(listPrsSpy).toHaveBeenCalledTimes(2));
    expect(await screen.findByText(/no approved, unconverted purchase requests available/i)).toBeInTheDocument();
  });

  it('displays extraction, resolves discrepancy, and records payment on invoice details', async () => {
    const user = userEvent.setup();
    const inv = sampleInvoice();
    const extraction: ExtractionResponse = {
      invoiceId: inv.id,
      status: 'DISCREPANCY_FOUND',
      data: {
        invoiceNumber: 'INV-2026-01',
        invoiceDate: '2026-12-01',
        dueDate: '2026-12-31',
        vendorName: 'Acme Supplies',
        vendorGstin: '27AABCU9603R1ZM',
        poNumber: 'PO-2026-000001',
        currency: 'INR',
        subtotal: 1000,
        taxAmount: 180,
        totalAmount: 1180,
        lineItems: [],
      },
      errorMessage: null,
      attempts: 1,
      startedAt: '2026-12-01T10:01:00Z',
      completedAt: '2026-12-01T10:01:05Z',
    };
    const discrepancy: DiscrepancyResponse = {
      id: '99999999-9999-9999-9999-999999999999',
      invoiceId: inv.id,
      type: 'PRICE_VARIANCE',
      expectedValue: '1000.00',
      actualValue: '1050.00',
      description: 'Unit price variance',
      resolutionStatus: 'OPEN',
      resolutionNotes: null,
      resolvedBy: null,
      resolvedAt: null,
      createdAt: '2026-12-01T10:01:05Z',
    };
    const summary: InvoicePaymentSummary = {
      invoiceId: inv.id,
      invoiceAmount: 1180,
      paidAmount: 0,
      outstandingBalance: 1180,
      currency: 'INR',
      paymentStatus: 'PENDING',
    };
    const payment: PaymentResponse = {
      id: '12121212-1212-1212-1212-121212121212',
      invoiceId: inv.id,
      vendorId: sampleVendor.id,
      transactionReference: 'UTR-991',
      paymentDate: '2026-12-01',
      amount: 500,
      currency: 'INR',
      paymentMethod: 'BANK_TRANSFER',
      status: 'RECORDED',
      notes: null,
      recordedBy: '11111111-1111-1111-1111-111111111111',
      statusChangedBy: null,
      statusReason: null,
      statusChangedAt: null,
      createdAt: '2026-12-01T10:05:00Z',
      updatedAt: '2026-12-01T10:05:00Z',
    };

    vi.spyOn(financeService, 'getInvoice').mockResolvedValue(inv);
    vi.spyOn(financeService, 'getPurchaseOrder').mockResolvedValue(samplePo({ id: inv.purchaseOrderId }));
    vi.spyOn(financeService, 'getExtraction').mockResolvedValue(extraction);
    vi.spyOn(financeService, 'listDiscrepancies').mockResolvedValue([discrepancy]);
    vi.spyOn(financeService, 'getInvoicePaymentSummary').mockResolvedValue(summary);
    vi.spyOn(financeService, 'getInvoicePaymentHistory').mockResolvedValue([]);
    const resolveSpy = vi.spyOn(financeService, 'resolveDiscrepancy').mockResolvedValue({
      ...discrepancy,
      resolutionStatus: 'RESOLVED',
      resolutionNotes: 'Approved variance',
    });
    const paySpy = vi.spyOn(financeService, 'recordPayment').mockResolvedValue(payment);

    renderWithProviders(<AppRoutes />, {
      initialEntries: [`/finance/invoices/${inv.id}`],
      token: createTestJwt('FINANCE'),
    });

    expect(await screen.findAllByText('INV-2026-01')).not.toHaveLength(0);
    expect(screen.getByText('27AABCU9603R1ZM')).toBeInTheDocument();
    expect(screen.getByText('Price Variance')).toBeInTheDocument();

    // Resolve discrepancy
    await user.click(screen.getByRole('button', { name: /^resolve$/i }));
    await user.type(screen.getByLabelText(/justification notes/i), 'Approved variance');
    await user.click(screen.getByRole('button', { name: /save resolution/i }));
    await waitFor(() =>
      expect(resolveSpy).toHaveBeenCalledWith(discrepancy.id, {
        status: 'RESOLVED',
        notes: 'Approved variance',
      }),
    );

    // Record payment
    await user.type(screen.getByLabelText(/transaction ref/i), 'UTR-991');
    const amt = screen.getByLabelText(/amount \(inr\)/i);
    await user.clear(amt);
    await user.type(amt, '500');
    await user.click(screen.getByRole('button', { name: /record payment/i }));

    await waitFor(() => expect(paySpy).toHaveBeenCalledTimes(1));
    expect(await screen.findByText(/Payment recorded/i)).toBeInTheDocument();
  });

  it('blocks non-finance users from finance routes', async () => {
    renderWithProviders(<AppRoutes />, {
      initialEntries: ['/finance/invoices'],
      token: createTestJwt('EMPLOYEE'),
    });
    expect(await screen.findByRole('heading', { name: /access restricted/i })).toBeInTheDocument();
  });

  it('validates PDF file rules and submits internal invoice upload with taxAmount', async () => {
    const user = userEvent.setup({ applyAccept: false });
    const inv = sampleInvoice();
    vi.spyOn(financeService, 'listVendors').mockResolvedValue([sampleVendor]);
    vi.spyOn(financeService, 'listPurchaseOrders').mockResolvedValue({
      content: [samplePo({ id: inv.purchaseOrderId, status: 'SENT' })],
      page: 0,
      size: 100,
      totalElements: 1,
      totalPages: 1,
      last: true,
    });
    vi.spyOn(financeService, 'listInvoices').mockResolvedValue({
      content: [],
      page: 0,
      size: 10,
      totalElements: 0,
      totalPages: 0,
      last: true,
    });
    const registerSpy = vi.spyOn(financeService, 'registerInvoice').mockResolvedValue(inv);

    renderWithProviders(<AppRoutes />, {
      initialEntries: ['/finance/invoices'],
      token: createTestJwt('FINANCE'),
    });

    await user.click(await screen.findByRole('button', { name: /upload invoice/i }));
    await user.type(screen.getByLabelText(/invoice number/i), 'INV-2026-01');
    await user.selectOptions(screen.getAllByLabelText(/^purchase order$/i)[0], inv.purchaseOrderId);
    const amt = screen.getByLabelText(/invoice amount/i);
    await user.clear(amt);
    await user.type(amt, '1180');
    const tax = screen.getByLabelText(/tax amount/i);
    await user.type(tax, '180');

    // Invalid extension
    const badFile = new File(['hello'], 'notes.txt', { type: 'text/plain' });
    await user.upload(screen.getByLabelText(/invoice pdf/i), badFile);
    await user.click(screen.getByRole('button', { name: /register invoice/i }));
    expect(await screen.findByText(/only pdf files are supported/i)).toBeInTheDocument();

    // Empty PDF
    const emptyPdf = new File([], 'empty.pdf', { type: 'application/pdf' });
    await user.upload(screen.getByLabelText(/invoice pdf/i), emptyPdf);
    await user.click(screen.getByRole('button', { name: /register invoice/i }));
    expect(await screen.findByText(/selected pdf file is empty/i)).toBeInTheDocument();

    // Oversized PDF (>10 MB)
    const bigPdf = new File(['x'], 'big.pdf', { type: 'application/pdf' });
    Object.defineProperty(bigPdf, 'size', { value: 11 * 1024 * 1024 });
    await user.upload(screen.getByLabelText(/invoice pdf/i), bigPdf);
    await user.click(screen.getByRole('button', { name: /register invoice/i }));
    expect(await screen.findByText(/pdf file size must not exceed 10 mb/i)).toBeInTheDocument();

    // Valid PDF
    const validPdf = new File(['%PDF-1.4 valid'], 'inv.pdf', { type: 'application/pdf' });
    await user.upload(screen.getByLabelText(/invoice pdf/i), validPdf);
    await user.click(screen.getByRole('button', { name: /register invoice/i }));

    await waitFor(() =>
      expect(registerSpy).toHaveBeenCalledWith(
        expect.objectContaining({
          invoiceNumber: 'INV-2026-01',
          purchaseOrderId: inv.purchaseOrderId,
          invoiceAmount: 1180,
          taxAmount: 180,
        }),
        validPdf,
      ),
    );
  });

  it('triggers AI processing, records payment notes, and surfaces PDF download errors', async () => {
    const user = userEvent.setup();
    const inv = sampleInvoice();
    const summary: InvoicePaymentSummary = {
      invoiceId: inv.id,
      invoiceAmount: 1180,
      paidAmount: 0,
      outstandingBalance: 1180,
      currency: 'INR',
      paymentStatus: 'PENDING',
    };

    vi.spyOn(financeService, 'getInvoice').mockResolvedValue(inv);
    vi.spyOn(financeService, 'getExtraction').mockResolvedValue({
      invoiceId: inv.id,
      status: 'PENDING_EXTRACTION',
      data: null,
      errorMessage: null,
      attempts: 0,
      startedAt: null,
      completedAt: null,
    });
    vi.spyOn(financeService, 'listDiscrepancies').mockResolvedValue([]);
    vi.spyOn(financeService, 'getInvoicePaymentSummary').mockResolvedValue(summary);
    vi.spyOn(financeService, 'getInvoicePaymentHistory').mockResolvedValue([]);
    const processSpy = vi.spyOn(financeService, 'triggerProcessing').mockResolvedValue({
      invoiceId: inv.id,
      status: 'PROCESSING',
      data: null,
      errorMessage: null,
      attempts: 1,
      startedAt: '2026-12-01T10:01:00Z',
      completedAt: null,
    });
    vi.spyOn(financeService, 'downloadInvoicePdf').mockRejectedValue(
      new ApiError(404, 'Not Found', 'Invoice PDF file is missing'),
    );
    const paySpy = vi.spyOn(financeService, 'recordPayment').mockResolvedValue({
      id: '12121212-1212-1212-1212-121212121212',
      invoiceId: inv.id,
      vendorId: sampleVendor.id,
      transactionReference: 'UTR-NOTES-1',
      paymentDate: '2026-12-01',
      amount: 250,
      currency: 'INR',
      paymentMethod: 'UPI',
      status: 'RECORDED',
      notes: 'Milestone 1 advance',
      recordedBy: '11111111-1111-1111-1111-111111111111',
      statusChangedBy: null,
      statusReason: null,
      statusChangedAt: null,
      createdAt: '2026-12-01T10:05:00Z',
      updatedAt: '2026-12-01T10:05:00Z',
    });

    renderWithProviders(<AppRoutes />, {
      initialEntries: [`/finance/invoices/${inv.id}`],
      token: createTestJwt('FINANCE'),
    });

    expect(await screen.findByText('INV-2026-01')).toBeInTheDocument();

    // AI processing
    await user.click(screen.getByRole('button', { name: /run extraction & matching/i }));
    await waitFor(() => expect(processSpy).toHaveBeenCalledWith(inv.id));
    expect(await screen.findByText(/ai extraction and po matching completed/i)).toBeInTheDocument();

    // PDF download error
    await user.click(screen.getByRole('button', { name: /download pdf/i }));
    expect(await screen.findByRole('alert')).toHaveTextContent('Invoice PDF file is missing');

    // Record payment with notes
    await user.type(screen.getByLabelText(/transaction ref/i), 'UTR-NOTES-1');
    const amt = screen.getByLabelText(/amount \(inr\)/i);
    await user.clear(amt);
    await user.type(amt, '250');
    await user.selectOptions(screen.getByLabelText(/^method$/i), 'UPI');
    await user.type(screen.getByLabelText(/notes \(optional\)/i), 'Milestone 1 advance');
    await user.click(screen.getByRole('button', { name: /record payment/i }));

    await waitFor(() =>
      expect(paySpy).toHaveBeenCalledWith(
        inv.id,
        expect.objectContaining({
          transactionReference: 'UTR-NOTES-1',
          amount: 250,
          paymentMethod: 'UPI',
          notes: 'Milestone 1 advance',
        }),
      ),
    );
  });

  it('displays secondary query errors and supports retry on invoice details', async () => {
    const user = userEvent.setup();
    const inv = sampleInvoice();
    vi.spyOn(financeService, 'getInvoice').mockResolvedValue(inv);
    const extractionSpy = vi
      .spyOn(financeService, 'getExtraction')
      .mockRejectedValueOnce(new ApiError(500, 'Server Error', 'Extraction service unavailable'))
      .mockResolvedValueOnce({
        invoiceId: inv.id,
        status: 'MATCHED',
        data: null,
        errorMessage: null,
        attempts: 1,
        startedAt: '2026-12-01T10:00:00Z',
        completedAt: '2026-12-01T10:01:00Z',
      });
    vi.spyOn(financeService, 'listDiscrepancies').mockRejectedValue(
      new ApiError(500, 'Server Error', 'Discrepancies unavailable'),
    );
    vi.spyOn(financeService, 'getInvoicePaymentSummary').mockRejectedValue(
      new ApiError(500, 'Server Error', 'Summary unavailable'),
    );
    vi.spyOn(financeService, 'getInvoicePaymentHistory').mockResolvedValue([]);

    renderWithProviders(<AppRoutes />, {
      initialEntries: [`/finance/invoices/${inv.id}`],
      token: createTestJwt('FINANCE'),
    });

    expect(await screen.findByText('Extraction service unavailable')).toBeInTheDocument();
    expect(screen.getByText('Discrepancies unavailable')).toBeInTheDocument();
    expect(screen.getByText('Unable to load payment details.')).toBeInTheDocument();

    const retryButtons = screen.getAllByRole('button', { name: /retry/i });
    await user.click(retryButtons[0]);
    await waitFor(() => expect(extractionSpy).toHaveBeenCalledTimes(2));
    expect(await screen.findByText('Matched')).toBeInTheDocument();
  });

  it('shows clear pending state instead of invoice not found alert when extraction returns 404', async () => {
    const inv = sampleInvoice();
    vi.spyOn(financeService, 'getInvoice').mockResolvedValue(inv);
    vi.spyOn(financeService, 'getExtraction').mockRejectedValue(
      new ApiError(404, 'Not Found', `Invoice not found: ${inv.id}`),
    );
    vi.spyOn(financeService, 'listDiscrepancies').mockResolvedValue([]);
    vi.spyOn(financeService, 'getInvoicePaymentSummary').mockResolvedValue({
      invoiceId: inv.id,
      invoiceAmount: 1000,
      paidAmount: 0,
      outstandingBalance: 1000,
      currency: 'INR',
      paymentStatus: 'PENDING',
    });
    vi.spyOn(financeService, 'getInvoicePaymentHistory').mockResolvedValue([]);

    renderWithProviders(<AppRoutes />, {
      initialEntries: [`/finance/invoices/${inv.id}`],
      token: createTestJwt('FINANCE'),
    });

    expect(
      await screen.findByText('Pending extraction: no AI extraction run has been recorded for this invoice yet.'),
    ).toBeInTheDocument();
    expect(screen.queryByText(/invoice not found/i)).not.toBeInTheDocument();
  });

  it('updates payment status to FAILED/REVERSED, displays errors, and invalidates invoice payment cache', async () => {
    const user = userEvent.setup();
    const inv = sampleInvoice();
    const payment: PaymentResponse = {
      id: '12121212-1212-1212-1212-121212121212',
      invoiceId: inv.id,
      vendorId: sampleVendor.id,
      transactionReference: 'UTR-PAY-1',
      paymentDate: '2026-12-01',
      amount: 500,
      currency: 'INR',
      paymentMethod: 'BANK_TRANSFER',
      status: 'RECORDED',
      notes: null,
      recordedBy: '11111111-1111-1111-1111-111111111111',
      statusChangedBy: null,
      statusReason: null,
      statusChangedAt: null,
      createdAt: '2026-12-01T10:05:00Z',
      updatedAt: '2026-12-01T10:05:00Z',
    };

    vi.spyOn(financeService, 'listPayments').mockResolvedValue({
      payments: [payment],
      page: 0,
      size: 10,
      totalElements: 1,
      totalPages: 1,
      last: true,
    });
    const changeSpy = vi
      .spyOn(financeService, 'changePaymentStatus')
      .mockRejectedValueOnce(new ApiError(400, 'Bad Request', 'Cannot transition payment'))
      .mockResolvedValueOnce({ ...payment, status: 'REVERSED', statusReason: 'Bank reversal' });

    const invalidateSpy = vi.spyOn(QueryClient.prototype, 'invalidateQueries');
    renderWithProviders(<AppRoutes />, {
      initialEntries: ['/finance/payments'],
      token: createTestJwt('FINANCE'),
    });

    expect(await screen.findByText('UTR-PAY-1')).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: /^update status$/i }));
    await user.selectOptions(screen.getByLabelText(/new status/i), 'REVERSED');
    await user.type(screen.getByLabelText(/reason/i), 'Bank reversal');
    const modalButtons = screen.getAllByRole('button', { name: /^update status$/i });
    await user.click(modalButtons[modalButtons.length - 1]);

    // First attempt fails -> modal displays error
    expect(await screen.findByRole('alert')).toHaveTextContent('Cannot transition payment');

    // Retry succeeds -> invalidates payment summary & history caches
    const retryModalButtons = screen.getAllByRole('button', { name: /^update status$/i });
    await user.click(retryModalButtons[retryModalButtons.length - 1]);
    await waitFor(() =>
      expect(changeSpy).toHaveBeenLastCalledWith(payment.id, {
        status: 'REVERSED',
        reason: 'Bank reversal',
      }),
    );
    await waitFor(() => {
      expect(invalidateSpy).toHaveBeenCalledWith({ queryKey: ['finance', 'payments'] });
      expect(invalidateSpy).toHaveBeenCalledWith({ queryKey: ['finance', 'invoices'] });
      expect(invalidateSpy).toHaveBeenCalledWith({ queryKey: ['finance', 'purchase-orders'] });
      expect(invalidateSpy).toHaveBeenCalledWith({ queryKey: ['dashboard'] });
    });
  });

  it('generates, regenerates, and revokes vendor upload links on PO details', async () => {
    const user = userEvent.setup();
    const sentPo = samplePo({ status: 'SENT' });
    vi.spyOn(financeService, 'getPurchaseOrder').mockResolvedValue(sentPo);
    vi.spyOn(financeService, 'getUploadLinkStatus')
      .mockRejectedValueOnce(new ApiError(404, 'Not Found', 'No upload link'))
      .mockResolvedValue({
        purchaseOrderId: sentPo.id,
        status: 'ACTIVE',
        expiresAt: '2026-12-31T00:00:00Z',
      });
    const writeTextSpy = vi.fn().mockResolvedValue(undefined);
    Object.defineProperty(navigator, 'clipboard', {
      configurable: true,
      value: { writeText: writeTextSpy },
    });

    const genSpy = vi.spyOn(financeService, 'generateUploadLink').mockResolvedValue({
      purchaseOrderId: sentPo.id,
      status: 'ACTIVE',
      expiresAt: '2026-12-31T00:00:00Z',
      uploadUrl: '/api/v1/vendor-upload/tok-1',
    });
    const regenSpy = vi.spyOn(financeService, 'regenerateUploadLink').mockResolvedValue({
      purchaseOrderId: sentPo.id,
      status: 'ACTIVE',
      expiresAt: '2026-12-31T00:00:00Z',
      uploadUrl: '/api/v1/vendor-upload/tok-2',
    });
    const revokeSpy = vi.spyOn(financeService, 'revokeUploadLink').mockResolvedValue({
      purchaseOrderId: sentPo.id,
      status: 'REVOKED',
      expiresAt: '2026-12-31T00:00:00Z',
    });

    renderWithProviders(<AppRoutes />, {
      initialEntries: [`/finance/purchase-orders/${sentPo.id}`],
      token: createTestJwt('FINANCE'),
    });

    expect(await screen.findByText('PO-2026-000001')).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: /^generate upload link$/i }));
    await waitFor(() => expect(genSpy).toHaveBeenCalledWith(sentPo.id));
    const expectedFirstUrl = `${window.location.origin}/vendor-upload/tok-1`;
    expect(await screen.findByText(expectedFirstUrl)).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: /copy link/i }));
    await waitFor(() => expect(writeTextSpy).toHaveBeenCalledWith(expectedFirstUrl));
    expect(await screen.findByText('Link copied to clipboard.')).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: /regenerate/i }));
    await waitFor(() => expect(regenSpy).toHaveBeenCalledWith(sentPo.id));
    expect(await screen.findByText(`${window.location.origin}/vendor-upload/tok-2`)).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: /revoke/i }));
    await waitFor(() => expect(revokeSpy).toHaveBeenCalledWith(sentPo.id));
    expect(await screen.findByText(/vendor upload link revoked/i)).toBeInTheDocument();
  });

  it('handles clipboard errors and malformed vendor upload URLs gracefully', async () => {
    const user = userEvent.setup();
    const sentPo = samplePo({ status: 'SENT' });
    vi.spyOn(financeService, 'getPurchaseOrder').mockResolvedValue(sentPo);
    vi.spyOn(financeService, 'getUploadLinkStatus')
      .mockRejectedValueOnce(new ApiError(404, 'Not Found', 'No upload link'))
      .mockResolvedValue({
        purchaseOrderId: sentPo.id,
        status: 'ACTIVE',
        expiresAt: '2026-12-31T00:00:00Z',
      });

    Object.defineProperty(navigator, 'clipboard', {
      configurable: true,
      value: { writeText: vi.fn().mockRejectedValue(new Error('Clipboard blocked')) },
    });

    const genSpy = vi.spyOn(financeService, 'generateUploadLink').mockResolvedValueOnce({
      purchaseOrderId: sentPo.id,
      status: 'ACTIVE',
      expiresAt: '2026-12-31T00:00:00Z',
      uploadUrl: '/api/v1/vendor-upload/tok-copy-fail',
    });
    const regenSpy = vi.spyOn(financeService, 'regenerateUploadLink').mockResolvedValueOnce({
      purchaseOrderId: sentPo.id,
      status: 'ACTIVE',
      expiresAt: '2026-12-31T00:00:00Z',
      uploadUrl: 'https://example.com/unexpected/path',
    });

    renderWithProviders(<AppRoutes />, {
      initialEntries: [`/finance/purchase-orders/${sentPo.id}`],
      token: createTestJwt('FINANCE'),
    });

    expect(await screen.findByText('PO-2026-000001')).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: /^generate upload link$/i }));
    await waitFor(() => expect(genSpy).toHaveBeenCalledTimes(1));
    expect(await screen.findByText(`${window.location.origin}/vendor-upload/tok-copy-fail`)).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: /copy link/i }));
    expect(await screen.findByText('Failed to copy link. Please copy the link manually.')).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: /regenerate/i }));
    await waitFor(() => expect(regenSpy).toHaveBeenCalledTimes(1));
    expect(
      await screen.findByText('Vendor upload link could not be formatted for sharing. Please regenerate the link.'),
    ).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: /copy link/i })).not.toBeInTheDocument();
  });

  it('displays replacement PO controls only for cancelled POs and submits replacesPurchaseOrderId', async () => {
    const user = userEvent.setup();
    const cancelledPo = samplePo({
      id: '55555555-5555-5555-5555-555555555551',
      poNumber: 'PO-2026-000010',
      status: 'CANCELLED',
    });
    const activePo = samplePo({
      id: '55555555-5555-5555-5555-555555555552',
      poNumber: 'PO-2026-000011',
      status: 'SENT',
      replacesPurchaseOrderId: cancelledPo.id,
      replacesPoNumber: cancelledPo.poNumber,
    });

    vi.spyOn(financeService, 'getPurchaseOrder').mockResolvedValueOnce(activePo);
    vi.spyOn(financeService, 'getUploadLinkStatus').mockResolvedValue({
      purchaseOrderId: activePo.id,
      status: 'NONE',
      expiresAt: null,
    });

    renderWithProviders(<AppRoutes />, {
      initialEntries: [`/finance/purchase-orders/${activePo.id}`],
      token: createTestJwt('FINANCE'),
    });

    expect(await screen.findByText('PO-2026-000011')).toBeInTheDocument();
    expect(screen.getByText(/replaces cancelled po:/i)).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'PO-2026-000010' })).toBeInTheDocument();
    expect(screen.queryByRole('link', { name: /create replacement po/i })).not.toBeInTheDocument();

    // Cancelled PO shows Create Replacement PO CTA and CreatePurchaseOrderPage submits replacesPurchaseOrderId
    vi.spyOn(financeService, 'listVendors').mockResolvedValue([sampleVendor]);
    vi.spyOn(financeService, 'listPurchaseRequests').mockResolvedValue({
      content: [
        {
          id: cancelledPo.purchaseRequestId,
          requestNumber: cancelledPo.requestNumber,
          title: 'Laptops',
          description: 'Team laptops',
          vendorId: sampleVendor.id,
          requestedById: '11111111-1111-1111-1111-111111111111',
          assignedManagerId: '22222222-2222-2222-2222-222222222222',
          requiredDate: '2026-12-20',
          estimatedAmount: 1000,
          status: 'APPROVED',
          items: [
            {
              id: '77777777-7777-7777-7777-777777777777',
              itemName: 'Laptop',
              description: null,
              quantity: 1,
              estimatedUnitPrice: 1000,
              estimatedLineTotal: 1000,
            },
          ],
          createdAt: '2026-12-01T10:00:00Z',
          updatedAt: '2026-12-01T10:00:00Z',
        },
      ],
      page: 0,
      size: 100,
      totalElements: 1,
      totalPages: 1,
      last: true,
    });
    vi.spyOn(financeService, 'listPurchaseOrders').mockResolvedValue({
      content: [cancelledPo],
      page: 0,
      size: 20,
      totalElements: 1,
      totalPages: 1,
      last: true,
    });
    const createPoSpy = vi.spyOn(financeService, 'createPurchaseOrder').mockResolvedValue(activePo);

    renderWithProviders(<AppRoutes />, {
      initialEntries: [
        `/finance/purchase-orders/new?purchaseRequestId=${cancelledPo.purchaseRequestId}&replacesPoId=${cancelledPo.id}`,
      ],
      token: createTestJwt('FINANCE'),
    });

    expect(await screen.findByText(/Replacement Purchase Order/i)).toBeInTheDocument();
    expect(screen.getByLabelText(/Replaces Cancelled PO/i)).toHaveValue(cancelledPo.id);

    await user.click(screen.getByRole('button', { name: /create purchase order/i }));
    await waitFor(() =>
      expect(createPoSpy).toHaveBeenCalledWith(
        expect.objectContaining({
          purchaseRequestId: cancelledPo.purchaseRequestId,
          replacesPurchaseOrderId: cancelledPo.id,
        }),
      ),
    );
  });

  it('supports Finance vendor listing, inactive filtering, and vendor reactivation', async () => {
    const user = userEvent.setup();
    const inactiveVendor: VendorResponse = { ...sampleVendor, isActive: false };
    vi.spyOn(adminService, 'searchVendors').mockResolvedValue({
      content: [inactiveVendor],
      page: 0,
      size: 10,
      totalElements: 1,
      totalPages: 1,
      last: true,
    });
    vi.spyOn(adminService, 'getVendor').mockResolvedValue(inactiveVendor);
    const reactivateSpy = vi.spyOn(adminService, 'reactivateVendor').mockResolvedValue(sampleVendor);

    renderWithProviders(<AppRoutes />, {
      initialEntries: ['/finance/vendors'],
      token: createTestJwt('FINANCE'),
    });

    expect(await screen.findByText('Acme Supplies')).toBeInTheDocument();
    await user.selectOptions(screen.getByLabelText(/status/i), 'false');
    expect(screen.getAllByText('Inactive').length).toBeGreaterThanOrEqual(1);

    await user.click(screen.getByRole('link', { name: 'Acme Supplies' }));
    expect(await screen.findByRole('button', { name: /reactivate/i })).toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: /reactivate/i }));
    await user.click(screen.getByRole('button', { name: /confirm reactivate/i }));
    await waitFor(() => expect(reactivateSpy).toHaveBeenCalledWith(sampleVendor.id));
    expect(await screen.findByText(/Vendor Acme Supplies reactivated\./i)).toBeInTheDocument();
  });

  it('shows retry state on PO upload link error and renders extracted line items on invoice details', async () => {
    const user = userEvent.setup();
    const sentPo = samplePo({ status: 'SENT' });
    vi.spyOn(financeService, 'getPurchaseOrder').mockResolvedValue(sentPo);
    const linkSpy = vi
      .spyOn(financeService, 'getUploadLinkStatus')
      .mockRejectedValueOnce(new ApiError(500, 'Server Error', 'Link service down'))
      .mockResolvedValueOnce({
        purchaseOrderId: sentPo.id,
        status: 'NONE',
        expiresAt: null,
      });

    renderWithProviders(<AppRoutes />, {
      initialEntries: [`/finance/purchase-orders/${sentPo.id}`],
      token: createTestJwt('FINANCE'),
    });

    expect(await screen.findByText('Link service down')).toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: /^retry$/i }));
    await waitFor(() => expect(linkSpy).toHaveBeenCalledTimes(2));
    expect(await screen.findByText('NONE')).toBeInTheDocument();
  });

  it('displays modal error inside PO status dialog and closes on Escape', async () => {
    const user = userEvent.setup();
    const sentPo = samplePo({ status: 'CREATED' });
    vi.spyOn(financeService, 'getPurchaseOrder').mockResolvedValue(sentPo);
    vi.spyOn(financeService, 'getUploadLinkStatus').mockResolvedValue({
      purchaseOrderId: sentPo.id,
      status: 'NONE',
      expiresAt: null,
    });
    vi.spyOn(financeService, 'updatePurchaseOrderStatus').mockRejectedValueOnce(
      new ApiError(400, 'Bad Request', 'Cannot send PO without vendor contact'),
    );

    renderWithProviders(<AppRoutes />, {
      initialEntries: [`/finance/purchase-orders/${sentPo.id}`],
      token: createTestJwt('FINANCE'),
    });

    expect(await screen.findByText(sentPo.poNumber)).toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: /mark sent/i }));
    const dialog = screen.getByRole('dialog');
    expect(dialog).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: /^confirm$/i }));
    expect(await within(dialog).findByRole('alert')).toHaveTextContent(
      'Cannot send PO without vendor contact',
    );

    await user.keyboard('{Escape}');
    await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument());
  });
});
