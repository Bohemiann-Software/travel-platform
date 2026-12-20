package com.travelplatform.service;

import com.travelplatform.exception.BadRequestException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.UUID;

/**
 * Keeps the pictures an admin uploads (hotel and activity photos, slides) in a folder on the server's disk and
 * hands back the address they are served from. The kind of file is read from its first bytes, not from its name,
 * so a script renamed to .jpg is refused. On a host whose disk is wiped at each deploy the folder (UPLOADS_DIR) must
 * point at a persistent disk, or the pictures are gone with the next deploy.
 */
@Service
public class UploadService {

    /** The address under which the folder is served. */
    public static final String URL_PREFIX = "/uploads/";

    private final Path directory;
    private final long maxBytes;

    public UploadService(
            @Value("${app.uploads.dir:./uploads}") String directory,
            @Value("${app.uploads.max-bytes:8388608}") long maxBytes) {
        this.directory = Path.of(directory).toAbsolutePath().normalize();
        this.maxBytes = maxBytes;
    }

    public Path directory() {
        return directory;
    }

    /** Stores a picture and returns its address, such as /uploads/6f2c….jpg. */
    public String store(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new BadRequestException("Choose a picture to upload");
        }
        if (file.getSize() > maxBytes) {
            throw new BadRequestException("The picture is too big: " + (maxBytes / 1024 / 1024) + " MB at most");
        }
        try {
            byte[] head;
            try (InputStream in = file.getInputStream()) {
                head = in.readNBytes(16);
            }
            String extension = extensionOf(head);
            if (extension == null) {
                throw new BadRequestException("Only JPEG, PNG, WebP and GIF pictures can be uploaded");
            }
            Files.createDirectories(directory);
            String name = UUID.randomUUID() + "." + extension;
            try (InputStream in = file.getInputStream()) {
                Files.copy(in, directory.resolve(name), StandardCopyOption.REPLACE_EXISTING);
            }
            return URL_PREFIX + name;
        } catch (IOException ex) {
            throw new IllegalStateException("The picture could not be saved", ex);
        }
    }

    /** jpg, png, webp or gif by the first bytes of the file; null for anything else. */
    static String extensionOf(byte[] head) {
        if (head.length >= 3 && (head[0] & 0xFF) == 0xFF && (head[1] & 0xFF) == 0xD8 && (head[2] & 0xFF) == 0xFF) {
            return "jpg";
        }
        if (head.length >= 8 && (head[0] & 0xFF) == 0x89 && head[1] == 'P' && head[2] == 'N' && head[3] == 'G') {
            return "png";
        }
        if (head.length >= 6 && head[0] == 'G' && head[1] == 'I' && head[2] == 'F' && head[3] == '8') {
            return "gif";
        }
        if (head.length >= 12 && head[0] == 'R' && head[1] == 'I' && head[2] == 'F' && head[3] == 'F'
                && head[8] == 'W' && head[9] == 'E' && head[10] == 'B' && head[11] == 'P') {
            return "webp";
        }
        return null;
    }
}
