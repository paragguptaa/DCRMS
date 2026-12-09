package com.dcrms.service;

import com.dcrms.exception.InvalidFileException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockMultipartFile;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class FileStorageServiceTest {

    @TempDir
    Path tempDir;

    private FileStorageService service;

    @BeforeEach
    void setUp() {
        service = new FileStorageService(tempDir.toString(), 2 * 1024 * 1024, "jpg,jpeg,png,webp");
    }

    @Test
    void store_validJpeg_succeeds() {
        MockMultipartFile file = new MockMultipartFile(
                "image", "photo.jpg", "image/jpeg", new byte[]{1, 2, 3});
        String key = service.store(file, "complaints");
        assertTrue(key.startsWith("complaints/"));
        assertTrue(key.endsWith(".jpg"));
        assertTrue(service.resolve(key).toFile().exists());
    }

    @Test
    void store_emptyFile_throws() {
        MockMultipartFile file = new MockMultipartFile("image", "photo.jpg", "image/jpeg", new byte[0]);
        assertThrows(InvalidFileException.class, () -> service.store(file, "complaints"));
    }

    @Test
    void store_oversizedFile_throws() {
        byte[] tooBig = new byte[3 * 1024 * 1024];
        MockMultipartFile file = new MockMultipartFile("image", "photo.jpg", "image/jpeg", tooBig);
        assertThrows(InvalidFileException.class, () -> service.store(file, "complaints"));
    }

    @Test
    void store_disallowedExtension_throws() {
        MockMultipartFile file = new MockMultipartFile(
                "image", "malware.exe", "application/octet-stream", new byte[]{1, 2, 3});
        assertThrows(InvalidFileException.class, () -> service.store(file, "complaints"));
    }

    @Test
    void store_mismatchedMimeType_throws() {
        // .jpg extension but a non-image content type - should be rejected
        MockMultipartFile file = new MockMultipartFile(
                "image", "photo.jpg", "application/octet-stream", new byte[]{1, 2, 3});
        assertThrows(InvalidFileException.class, () -> service.store(file, "complaints"));
    }

    @Test
    void store_pathTraversalFilename_throws() {
        MockMultipartFile file = new MockMultipartFile(
                "image", "../../etc/passwd.jpg", "image/jpeg", new byte[]{1, 2, 3});
        assertThrows(InvalidFileException.class, () -> service.store(file, "complaints"));
    }

    @Test
    void store_generatesUniqueFilenames_neverTrustsOriginalName() {
        MockMultipartFile file1 = new MockMultipartFile("image", "same-name.jpg", "image/jpeg", new byte[]{1});
        MockMultipartFile file2 = new MockMultipartFile("image", "same-name.jpg", "image/jpeg", new byte[]{2});
        String key1 = service.store(file1, "complaints");
        String key2 = service.store(file2, "complaints");
        assertNotEquals(key1, key2);
    }

    @Test
    void resolve_pathOutsideRoot_throws() {
        assertThrows(InvalidFileException.class, () -> service.resolve("../../etc/passwd"));
    }
}
