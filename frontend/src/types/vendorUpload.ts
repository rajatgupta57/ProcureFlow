import type { InvoiceResponse, VendorSubmittedInvoiceSummary, VendorUploadLinkStatus } from './finance';

export type { InvoiceResponse, VendorSubmittedInvoiceSummary, VendorUploadLinkStatus };

export interface VendorInvoiceSubmission {
  invoiceNumber: string;
  invoiceDate: string;
  dueDate?: string;
  invoiceAmount: number;
  taxAmount?: number;
}
