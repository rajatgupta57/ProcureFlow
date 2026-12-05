package com.procureflow.invoice;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.Resource;
import org.springframework.mock.web.MockMultipartFile;

/**
 * Live integration test for {@link SupabaseFileStorageService} against the configured
 * private Supabase Storage bucket. Automatically skipped when SUPABASE_URL or
 * SUPABASE_SERVICE_ROLE_KEY is not present in the environment.
 */
class SupabaseFileStorageServiceIntegrationTest {

    @Test
    void storeLoadAndDeleteSyntheticPdfAgainstLiveSupabaseBucket() throws Exception {
        String supabaseUrl = System.getenv("SUPABASE_URL");
        String serviceRoleKey = System.getenv("SUPABASE_SERVICE_ROLE_KEY");
        String bucket = System.getenv("SUPABASE_BUCKET");
        if (bucket == null || bucket.isBlank()) {
            bucket = "procureflow-invoices";
        }

        Assumptions.assumeTrue(
                supabaseUrl != null && !supabaseUrl.isBlank()
                        && serviceRoleKey != null && !serviceRoleKey.isBlank(),
                "Skipping live Supabase integration test: SUPABASE_URL / SUPABASE_SERVICE_ROLE_KEY not set");

        SupabaseFileStorageService storage = new SupabaseFileStorageService(supabaseUrl, bucket, serviceRoleKey);
        byte[] syntheticPdf = "%PDF-1.4\n% ProcureFlow live SupabaseFileStorageService integration test\n%%EOF\n"
                .getBytes(StandardCharsets.US_ASCII);
        MockMultipartFile multipartFile = new MockMultipartFile(
                "file", "synthetic-invoice.pdf", "application/pdf", syntheticPdf);

        String storedReference = null;
        try {
            FileStorageService.StoredFile stored = storage.store(multipartFile);
            storedReference = stored.reference();

            assertTrue(storedReference.matches("[0-9a-fA-F-]{36}\\.pdf"));
            assertEquals("synthetic-invoice.pdf", stored.originalFileName());
            assertEquals(syntheticPdf.length, stored.sizeBytes());

            Resource loaded = storage.load(storedReference);
            assertEquals(storedReference, loaded.getFilename());
            assertArrayEquals(syntheticPdf, loaded.getContentAsByteArray());

            storage.delete(storedReference);
            String deletedRef = storedReference;
            storedReference = null;

            assertThrows(IOException.class, () -> storage.load(deletedRef));
        } finally {
            if (storedReference != null) {
                storage.delete(storedReference);
            }
        }
    }
}
