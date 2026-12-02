import { publicApiClient } from './apiClient';
import type {
  InvoiceResponse,
  VendorInvoiceSubmission,
  VendorUploadLinkStatus,
} from '../types/vendorUpload';

export const vendorUploadService = {
  async validateLink(token: string): Promise<VendorUploadLinkStatus> {
    const { data } = await publicApiClient.get<VendorUploadLinkStatus>(`/api/v1/vendor-upload/${token}`);
    return data;
  },

  async uploadInvoice(
    token: string,
    invoice: VendorInvoiceSubmission,
    file: File,
    onProgress?: (percent: number) => void,
  ): Promise<InvoiceResponse> {
    const formData = new FormData();
    formData.append('invoice', new Blob([JSON.stringify(invoice)], { type: 'application/json' }));
    formData.append('file', file);

    const { data } = await publicApiClient.post<InvoiceResponse>(
      `/api/v1/vendor-upload/${token}`,
      formData,
      {
        onUploadProgress: (evt) => {
          if (onProgress && evt.total && evt.total > 0) {
            onProgress(Math.round((evt.loaded * 100) / evt.total));
          }
        },
      },
    );
    return data;
  },
};
