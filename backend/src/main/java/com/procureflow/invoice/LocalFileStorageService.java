package com.procureflow.invoice;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.io.Resource;
import org.springframework.core.io.UrlResource;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

@Service
@ConditionalOnProperty(name = "procureflow.invoice.storage-provider", havingValue = "local", matchIfMissing = true)
public class LocalFileStorageService implements FileStorageService {
    private final Path root;
    public LocalFileStorageService(@Value("${procureflow.invoice.storage-dir:./uploads/invoices}") String directory) {
        root = Paths.get(directory).toAbsolutePath().normalize();
    }
    @Override public StoredFile store(MultipartFile file) throws IOException {
        Files.createDirectories(root);
        String key = UUID.randomUUID() + ".pdf";
        Files.copy(file.getInputStream(), root.resolve(key));
        String sanitized = sanitizeFileName(file.getOriginalFilename());
        return new StoredFile(key, sanitized, file.getSize());
    }

    static String sanitizeFileName(String originalFilename) {
        String rawName = originalFilename == null ? "invoice.pdf" : originalFilename;
        int lastSlash = Math.max(rawName.lastIndexOf('/'), rawName.lastIndexOf('\\'));
        String baseName = lastSlash >= 0 ? rawName.substring(lastSlash + 1) : rawName;
        String sanitized = baseName.replaceAll("[\\p{Cntrl}\\\\/\"<>|:*?]", "_").trim();
        if (sanitized.isBlank()) {
            return "invoice.pdf";
        }
        if (sanitized.length() > 255) {
            return sanitized.substring(sanitized.length() - 255);
        }
        return sanitized;
    }
    @Override public Resource load(String reference) throws IOException {
        if (reference == null || !reference.matches("[0-9a-fA-F-]{36}\\.pdf")) throw new IOException("Invalid stored file reference");
        Path file = root.resolve(reference).normalize();
        if (!file.getParent().equals(root) || !Files.exists(file)) throw new IOException("Invoice file not found");
        return new UrlResource(file.toUri());
    }
    @Override public void delete(String reference) throws IOException {
        if (reference != null && reference.matches("[0-9a-fA-F-]{36}\\.pdf")) Files.deleteIfExists(root.resolve(reference).normalize());
    }
}
