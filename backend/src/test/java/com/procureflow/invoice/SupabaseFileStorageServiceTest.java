package com.procureflow.invoice;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import java.io.IOException;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.core.io.Resource;
import org.springframework.mock.web.MockMultipartFile;

class SupabaseFileStorageServiceTest {
    private static final String URL = "https://example-project.supabase.co/";
    private static final String BUCKET = "procureflow-invoices";
    private static final String KEY = "test-service-role-key";

    @Test
    @SuppressWarnings("unchecked")
    void storesLoadsAndDeletesUuidPdfObjectsSafely() throws Exception {
        HttpClient client = mock(HttpClient.class);
        HttpResponse<byte[]> uploadRes = mock(HttpResponse.class);
        when(uploadRes.statusCode()).thenReturn(200);
        HttpResponse<byte[]> downloadRes = mock(HttpResponse.class);
        when(downloadRes.statusCode()).thenReturn(200);
        when(downloadRes.body()).thenReturn("%PDF-1.4 sample".getBytes());
        HttpResponse<byte[]> deleteRes = mock(HttpResponse.class);
        when(deleteRes.statusCode()).thenReturn(200);

        when(client.send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class)))
                .thenReturn(uploadRes, downloadRes, deleteRes);

        SupabaseFileStorageService storage = new SupabaseFileStorageService(client, URL, BUCKET, KEY);
        MockMultipartFile file = new MockMultipartFile(
                "file", "../../evil\\invoice?.pdf", "application/pdf", "%PDF-1.4 sample".getBytes());

        FileStorageService.StoredFile stored = storage.store(file);
        assertTrue(stored.reference().matches("[0-9a-fA-F-]{36}\\.pdf"));
        assertEquals("invoice_.pdf", stored.originalFileName());
        assertEquals(file.getSize(), stored.sizeBytes());

        Resource resource = storage.load(stored.reference());
        assertEquals(stored.reference(), resource.getFilename());
        assertArrayEquals("%PDF-1.4 sample".getBytes(), resource.getContentAsByteArray());

        assertDoesNotThrow(() -> storage.delete(stored.reference()));
        verify(client, times(3)).send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class));
    }

    @Test
    @SuppressWarnings("unchecked")
    void rejectsPathTraversalAndHandlesHttpFailuresSafely() throws Exception {
        HttpClient client = mock(HttpClient.class);
        SupabaseFileStorageService storage = new SupabaseFileStorageService(client, URL, BUCKET, KEY);

        assertThrows(IOException.class, () -> storage.load("../secret.pdf"));
        assertThrows(IOException.class, () -> storage.load("folder/file.pdf"));
        storage.delete("../secret.pdf");
        verifyNoInteractions(client);

        HttpResponse<byte[]> notFound = mock(HttpResponse.class);
        when(notFound.statusCode()).thenReturn(404);
        HttpResponse<byte[]> serverError = mock(HttpResponse.class);
        when(serverError.statusCode()).thenReturn(500);
        when(client.send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class)))
                .thenReturn(notFound, serverError, notFound, serverError);

        String ref = UUID.randomUUID() + ".pdf";
        IOException missingEx = assertThrows(IOException.class, () -> storage.load(ref));
        assertEquals("Invoice file not found", missingEx.getMessage());

        IOException loadErr = assertThrows(IOException.class, () -> storage.load(ref));
        assertFalse(loadErr.getMessage().contains(KEY));

        assertDoesNotThrow(() -> storage.delete(ref)); // 404 is idempotent
        IOException deleteErr = assertThrows(IOException.class, () -> storage.delete(ref));
        assertFalse(deleteErr.getMessage().contains(KEY));
    }

    @Test
    void validatesRequiredConfigOnlyWhenSupabaseSelected() {
        HttpClient client = mock(HttpClient.class);
        assertThrows(IllegalStateException.class, () -> new SupabaseFileStorageService(client, "", BUCKET, KEY));
        assertThrows(IllegalStateException.class, () -> new SupabaseFileStorageService(client, "ftp://bad", BUCKET, KEY));
        assertThrows(IllegalStateException.class, () -> new SupabaseFileStorageService(client, URL, "../bad", KEY));
        assertThrows(IllegalStateException.class, () -> new SupabaseFileStorageService(client, URL, BUCKET, ""));

        ApplicationContextRunner runner = new ApplicationContextRunner()
                .withUserConfiguration(LocalFileStorageService.class, SupabaseFileStorageService.class);

        runner.run(ctx -> {
            assertEquals(1, ctx.getBeansOfType(FileStorageService.class).size());
            assertTrue(ctx.getBean(FileStorageService.class) instanceof LocalFileStorageService);
        });

        runner.withPropertyValues(
                "procureflow.invoice.storage-provider=supabase",
                "procureflow.invoice.supabase.url=https://example-project.supabase.co",
                "procureflow.invoice.supabase.bucket=procureflow-invoices",
                "procureflow.invoice.supabase.service-role-key=test-key")
                .run(ctx -> {
                    assertEquals(1, ctx.getBeansOfType(FileStorageService.class).size());
                    assertTrue(ctx.getBean(FileStorageService.class) instanceof SupabaseFileStorageService);
                });
    }
}
