package com.estatevista.seeding;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

import org.springframework.web.multipart.MultipartFile;

/**
 * Minimal read-only {@link MultipartFile} used to feed operator-supplied
 * licensed image files through the approved sanitizer. The original filename is
 * never trusted beyond extension detection; the storage adapter still receives
 * only sanitized bytes and a server-generated UUID public identifier.
 */
final class SeedMultipartFile implements MultipartFile {

    private final Path path;
    private final byte[] bytes;

    SeedMultipartFile(Path path) throws IOException {
        this.path = path;
        this.bytes = Files.readAllBytes(path);
    }

    @Override
    public String getName() {
        return "file";
    }

    @Override
    public String getOriginalFilename() {
        return path.getFileName().toString();
    }

    @Override
    public String getContentType() {
        String name = getOriginalFilename().toLowerCase(Locale.ROOT);
        if (name.endsWith(".png")) {
            return "image/png";
        }
        if (name.endsWith(".webp")) {
            return "image/webp";
        }
        return "image/jpeg";
    }

    @Override
    public boolean isEmpty() {
        return bytes.length == 0;
    }

    @Override
    public long getSize() {
        return bytes.length;
    }

    @Override
    public byte[] getBytes() {
        return bytes.clone();
    }

    @Override
    public InputStream getInputStream() {
        return new ByteArrayInputStream(bytes);
    }

    @Override
    public void transferTo(File destination) throws IOException {
        Files.write(destination.toPath(), bytes);
    }
}
