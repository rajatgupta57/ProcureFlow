package com.procureflow.invoice;

import java.io.IOException;
import java.io.InputStream;
import org.springframework.core.io.Resource;
import org.springframework.web.multipart.MultipartFile;

public interface FileStorageService {
    StoredFile store(MultipartFile file) throws IOException;
    Resource load(String reference) throws IOException;
    void delete(String reference) throws IOException;
    record StoredFile(String reference, String originalFileName, long sizeBytes) { }
}
