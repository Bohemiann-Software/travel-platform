package com.travelplatform.service;

import com.travelplatform.entity.UploadedPicture;
import com.travelplatform.exception.BadRequestException;
import com.travelplatform.exception.ResourceNotFoundException;
import com.travelplatform.repository.UploadedPictureRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.time.Clock;
import java.util.UUID;

/**
 * Keeps the uploaded pictures (packages, activities, slides) in the database and hands back the address they are
 * served from. They are not files, because the server's disk is wiped at each deploy. The kind of picture is read from
 * its first bytes, not from its name, so a script renamed to .jpg is refused. The database is small and also holds the
 * bookings, so there is a limit on each picture, on the pictures of one traveller and on all of them together.
 */
@Service
public class UploadService {

    /** The address under which the pictures are served. */
    public static final String URL_PREFIX = "/uploads/";

    private final UploadedPictureRepository pictures;
    private final CurrentUserProvider currentUser;
    private final Clock clock;
    private final long maxBytes;
    private final long maxPerTraveller;
    private final long maxTotalBytes;

    public UploadService(
            UploadedPictureRepository pictures,
            CurrentUserProvider currentUser,
            Clock clock,
            @Value("${app.uploads.max-bytes}") long maxBytes,
            @Value("${app.uploads.max-per-traveller}") long maxPerTraveller,
            @Value("${app.uploads.max-total-bytes}") long maxTotalBytes) {
        this.pictures = pictures;
        this.currentUser = currentUser;
        this.clock = clock;
        this.maxBytes = maxBytes;
        this.maxPerTraveller = maxPerTraveller;
        this.maxTotalBytes = maxTotalBytes;
    }

    /** Stores a traveller's picture, if they have not reached their limit. */
    public String storeForTraveller(MultipartFile file) {
        if (pictures.countByOwnerId(currentUser.currentUserId()) >= maxPerTraveller) {
            throw new BadRequestException("You can upload " + maxPerTraveller + " pictures at most");
        }
        return store(file);
    }

    /** Stores a picture and returns its address, such as /uploads/6f2c….jpg. */
    public String store(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new BadRequestException("Choose a picture to upload");
        }
        if (file.getSize() > maxBytes) {
            throw new BadRequestException("The picture is too big: " + (maxBytes / 1024 / 1024) + " MB at most");
        }
        byte[] data;
        try {
            data = file.getBytes();
        } catch (IOException ex) {
            throw new IllegalStateException("The picture could not be read", ex);
        }
        String extension = extensionOf(data);
        if (extension == null) {
            throw new BadRequestException("Only JPEG, PNG, WebP and GIF pictures can be uploaded");
        }
        if (pictures.totalBytes() + data.length > maxTotalBytes) {
            throw new BadRequestException("There is no room for more pictures right now");
        }
        String name = UUID.randomUUID() + "." + extension;
        String contentType = "image/" + (extension.equals("jpg") ? "jpeg" : extension);
        pictures.save(new UploadedPicture(
                name, contentType, data, data.length, currentUser.currentUserId(), clock.instant()));
        return URL_PREFIX + name;
    }

    public UploadedPicture load(String name) {
        return pictures.findById(name)
                .orElseThrow(() -> new ResourceNotFoundException("Picture not found: " + name));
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
