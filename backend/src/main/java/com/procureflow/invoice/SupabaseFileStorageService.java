package com.procureflow.invoice;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

/**
 * Stores invoice PDFs in a private Supabase Storage bucket using the backend
 * service-role key without exposing bucket URLs or credentials.
 */
@Service
@ConditionalOnProperty(name = "procureflow.invoice.storage-provider", havingValue = "supabase")
public class SupabaseFileStorageService implements FileStorageService {
    private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(30);
    private static final String UUID_PDF_PATTERN = "[0-9a-fA-F-]{36}\\.pdf";
    private static final String BUCKET_PATTERN = "[a-z0-9][a-z0-9._-]{0,62}";

    private final HttpClient httpClient;
    private final String baseUrl;
    private final String bucket;
    private final String serviceRoleKey;

    @Autowired
    public SupabaseFileStorageService(
            @Value("${procureflow.invoice.supabase.url:}") String supabaseUrl,
            @Value("${procureflow.invoice.supabase.bucket:procureflow-invoices}") String bucket,
            @Value("${procureflow.invoice.supabase.service-role-key:}") String serviceRoleKey) {
        this(HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build(),
                supabaseUrl, bucket, serviceRoleKey);
    }

    SupabaseFileStorageService(HttpClient httpClient, String supabaseUrl, String bucket, String serviceRoleKey) {
        if (supabaseUrl == null || supabaseUrl.isBlank()) {
            throw new IllegalStateException("SUPABASE_URL must be configured when INVOICE_STORAGE_PROVIDER=supabase");
        }
        String normalizedUrl = supabaseUrl.trim().replaceAll("/+$", "");
        URI parsed = URI.create(normalizedUrl);
        String scheme = parsed.getScheme();
        if (scheme == null || (!scheme.equalsIgnoreCase("https") && !scheme.equalsIgnoreCase("http"))) {
            throw new IllegalStateException("SUPABASE_URL must be an http or https URL");
        }
        if (bucket == null || !bucket.trim().matches(BUCKET_PATTERN)) {
            throw new IllegalStateException("SUPABASE_BUCKET must be a valid lowercase bucket name");
        }
        if (serviceRoleKey == null || serviceRoleKey.isBlank()) {
            throw new IllegalStateException(
                    "SUPABASE_SERVICE_ROLE_KEY must be configured when INVOICE_STORAGE_PROVIDER=supabase");
        }
        this.httpClient = httpClient;
        this.baseUrl = normalizedUrl;
        this.bucket = bucket.trim();
        this.serviceRoleKey = serviceRoleKey.trim();
    }

    @Override
    public StoredFile store(MultipartFile file) throws IOException {
        String key = UUID.randomUUID() + ".pdf";
        byte[] content = file.getBytes();
        HttpRequest request = HttpRequest.newBuilder(objectUri(key))
                .timeout(REQUEST_TIMEOUT)
                .header("Authorization", "Bearer " + serviceRoleKey)
                .header("apikey", serviceRoleKey)
                .header("Content-Type", "application/pdf")
                .header("x-upsert", "false")
                .POST(HttpRequest.BodyPublishers.ofByteArray(content))
                .build();

        HttpResponse<byte[]> response = send(request, "upload");
        if (response.statusCode() < 200 || response.statusCode() >= 300) {
            throw new IOException("Object storage upload failed with HTTP " + response.statusCode());
        }
        String sanitized = LocalFileStorageService.sanitizeFileName(file.getOriginalFilename());
        return new StoredFile(key, sanitized, file.getSize());
    }

    @Override
    public Resource load(String reference) throws IOException {
        validateReference(reference);
        HttpRequest request = HttpRequest.newBuilder(objectUri(reference))
                .timeout(REQUEST_TIMEOUT)
                .header("Authorization", "Bearer " + serviceRoleKey)
                .header("apikey", serviceRoleKey)
                .GET()
                .build();

        HttpResponse<byte[]> response = send(request, "download");
        if (response.statusCode() == 404) {
            throw new IOException("Invoice file not found");
        }
        if (response.statusCode() < 200 || response.statusCode() >= 300) {
            throw new IOException("Object storage download failed with HTTP " + response.statusCode());
        }
        byte[] body = response.body() == null ? new byte[0] : response.body();
        return new ByteArrayResource(body) {
            @Override
            public String getFilename() {
                return reference;
            }
        };
    }

    @Override
    public void delete(String reference) throws IOException {
        if (reference == null || !reference.matches(UUID_PDF_PATTERN)) {
            return;
        }
        HttpRequest request = HttpRequest.newBuilder(objectUri(reference))
                .timeout(REQUEST_TIMEOUT)
                .header("Authorization", "Bearer " + serviceRoleKey)
                .header("apikey", serviceRoleKey)
                .DELETE()
                .build();

        HttpResponse<byte[]> response = send(request, "delete");
        if (response.statusCode() != 404 && (response.statusCode() < 200 || response.statusCode() >= 300)) {
            throw new IOException("Object storage delete failed with HTTP " + response.statusCode());
        }
    }

    private URI objectUri(String key) {
        return URI.create(baseUrl + "/storage/v1/object/" + bucket + "/" + key);
    }

    private void validateReference(String reference) throws IOException {
        if (reference == null || !reference.matches(UUID_PDF_PATTERN)) {
            throw new IOException("Invalid stored file reference");
        }
    }

    private HttpResponse<byte[]> send(HttpRequest request, String operation) throws IOException {
        try {
            return httpClient.send(request, HttpResponse.BodyHandlers.ofByteArray());
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new IOException("Object storage " + operation + " interrupted", ex);
        } catch (IOException ex) {
            throw new IOException("Object storage " + operation + " failed: " + ex.getClass().getSimpleName(), ex);
        }
    }
}
