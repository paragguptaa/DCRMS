package com.dcrms.service;

import com.dcrms.exception.InvalidFileException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Validates and stores citizen/staff-uploaded images (complaint photos, resolution proof).
 * Files are stored OUTSIDE src/main/resources/static so they are never served as raw
 * static content - they are only reachable through the authenticated file-serving
 * endpoint in FileServeController.
 */
@Service
public class FileStorageService {

    private static final Logger log = LoggerFactory.getLogger(FileStorageService.class);

    private static final Set<String> ALLOWED_MIME_TYPES = Set.of(
            "image/jpeg", "image/png", "image/webp"
    );

    private final Path rootDir;
    private final long maxSizeBytes;
    private final List<String> allowedExtensions;

    public FileStorageService(
            @Value("${dcrms.upload.dir}") String uploadDir,
            @Value("${dcrms.upload.max-size-bytes}") long maxSizeBytes,
            @Value("${dcrms.upload.allowed-extensions}") String allowedExtensionsCsv) {
        this.rootDir = Paths.get(uploadDir).toAbsolutePath().normalize();
        this.maxSizeBytes = maxSizeBytes;
        this.allowedExtensions = List.of(allowedExtensionsCsv.toLowerCase().split(","));
        try {
            Files.createDirectories(this.rootDir);
        } catch (IOException e) {
            throw new IllegalStateException("Could not create upload directory: " + rootDir, e);
        }
    }

    /**
     * Validates and stores a file under the given sub-folder ("complaints" or "resolutions").
     * Returns the relative storage key (subfolder/generatedFileName) - never trust or store
     * the client-supplied original filename.
     */
    public String store(MultipartFile file, String subFolder) {
        if (file == null || file.isEmpty()) {
            throw new InvalidFileException("Please choose a file to upload.");
        }
        if (file.getSize() > maxSizeBytes) {
            throw new InvalidFileException("File is too large. Maximum allowed size is "
                    + (maxSizeBytes / (1024 * 1024)) + "MB.");
        }

        String original = StringUtils.cleanPath(file.getOriginalFilename() == null ? "" : file.getOriginalFilename());
        String extension = extensionOf(original);
        if (extension.isEmpty() || !allowedExtensions.contains(extension)) {
            throw new InvalidFileException("Unsupported file type. Allowed: " + allowedExtensions);
        }

        String contentType = file.getContentType();
        if (contentType == null || !ALLOWED_MIME_TYPES.contains(contentType.toLowerCase())) {
            throw new InvalidFileException("Unsupported file content type: " + contentType);
        }

        // Reject path traversal attempts / suspicious names even though we regenerate
        // the filename anyway - defence in depth, and worth logging.
        if (original.contains("..") || original.contains("/") || original.contains("\\")) {
            log.warn("Rejected suspicious upload filename: {}", original);
            throw new InvalidFileException("Invalid file name.");
        }

        String generatedName = UUID.randomUUID() + "." + extension;

        try {
            Path folder = rootDir.resolve(subFolder).normalize();
            if (!folder.startsWith(rootDir)) {
                throw new InvalidFileException("Invalid upload path.");
            }
            Files.createDirectories(folder);
            Path target = folder.resolve(generatedName);
            try (InputStream in = file.getInputStream()) {
                Files.copy(in, target, StandardCopyOption.REPLACE_EXISTING);
            }
            log.info("Stored upload '{}' ({} bytes) as {}", original, file.getSize(), target);
            return subFolder + "/" + generatedName;
        } catch (IOException e) {
            throw new InvalidFileException("Could not save the uploaded file. Please try again.");
        }
    }

    /** Resolves a stored relative key (e.g. "complaints/uuid.jpg") to an absolute path for reading. */
    public Path resolve(String relativeKey) {
        Path resolved = rootDir.resolve(relativeKey).normalize();
        if (!resolved.startsWith(rootDir)) {
            throw new InvalidFileException("Invalid file reference.");
        }
        return resolved;
    }

    private String extensionOf(String filename) {
        int dot = filename.lastIndexOf('.');
        if (dot < 0 || dot == filename.length() - 1) return "";
        return filename.substring(dot + 1).toLowerCase();
    }
}
