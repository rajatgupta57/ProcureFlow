import type { InvoiceResponse, VendorUploadLinkStatus } from './finance';

export type { InvoiceResponse, VendorUploadLinkStatus };

export interface VendorInvoiceSubmission {
  invoiceNumber: string;
  invoiceDate: string;
  dueDate?: string;
  invoiceAmount: number;
  taxAmount?: number;
}
