package com.procureflow.invoice;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.procureflow.vendorupload.VendorUploadLinkController;
import com.procureflow.vendorupload.VendorUploadLinkService;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

class InvoiceExceptionHandlerTest {
    private InvoiceService invoiceService;
    private VendorUploadLinkService uploadLinkService;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        invoiceService = mock(InvoiceService.class);
        uploadLinkService = mock(VendorUploadLinkService.class);
        mvc = MockMvcBuilders
                .standaloneSetup(new InvoiceController(invoiceService), new VendorUploadLinkController(uploadLinkService))
                .setControllerAdvice(new InvoiceExceptionHandler())
                .build();
    }

    @Test
    void oversizedInternalInvoiceUploadReturns413ProblemDetail() throws Exception {
        when(invoiceService.register(any(), any(), any()))
                .thenThrow(new MaxUploadSizeExceededException(10L * 1024 * 1024));

        var invoice = new MockMultipartFile("invoice", "invoice", "application/json",
                ("{\"invoiceNumber\":\"INV-BIG\",\"purchaseOrderId\":\"" + UUID.randomUUID()
                        + "\",\"invoiceDate\":\"" + LocalDate.now() + "\",\"invoiceAmount\":100.00}")
                        .getBytes(StandardCharsets.UTF_8));
        var file = new MockMultipartFile("file", "big.pdf", "application/pdf",
                "%PDF-1.4".getBytes(StandardCharsets.UTF_8));

        mvc.perform(multipart("/api/v1/invoices").file(invoice).file(file))
                .andExpect(status().isPayloadTooLarge())
                .andExpect(jsonPath("$.status").value(413))
                .andExpect(jsonPath("$.title").value("File Too Large"))
                .andExpect(jsonPath("$.detail", containsString("10 MB")))
                .andExpect(jsonPath("$.type").value("https://api.procureflow.com/errors/file-too-large"))
                .andExpect(jsonPath("$.timestamp").exists());
    }

    @Test
    void oversizedPublicVendorUploadReturns413ProblemDetail() throws Exception {
        when(uploadLinkService.upload(any(), any(), any()))
                .thenThrow(new MaxUploadSizeExceededException(10L * 1024 * 1024));

        var invoice = new MockMultipartFile("invoice", "invoice", "application/json",
                ("{\"invoiceNumber\":\"V-BIG\",\"invoiceDate\":\"" + LocalDate.now()
                        + "\",\"invoiceAmount\":100.00}")
                        .getBytes(StandardCharsets.UTF_8));
        var file = new MockMultipartFile("file", "big.pdf", "application/pdf",
                "%PDF-1.4".getBytes(StandardCharsets.UTF_8));

        mvc.perform(multipart("/api/v1/vendor-upload/" + "A".repeat(43)).file(invoice).file(file))
                .andExpect(status().isPayloadTooLarge())
                .andExpect(jsonPath("$.status").value(413))
                .andExpect(jsonPath("$.title").value("File Too Large"))
                .andExpect(jsonPath("$.detail", containsString("10 MB")))
                .andExpect(jsonPath("$.type").value("https://api.procureflow.com/errors/file-too-large"))
                .andExpect(jsonPath("$.timestamp").exists());
    }
}
