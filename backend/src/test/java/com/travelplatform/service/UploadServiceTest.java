package com.travelplatform.service;

import com.travelplatform.exception.BadRequestException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockMultipartFile;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class UploadServiceTest {

    private static final byte[] JPEG = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0, 16, 'J', 'F', 'I', 'F'};

    @TempDir
    Path folder;

    @Test
    void keepsAPictureAndAnswersWithItsAddress() throws Exception {
        UploadService service = new UploadService(folder.toString(), 1024);

        String url = service.store(new MockMultipartFile("file", "x.png", "image/png", JPEG));

        assertThat(url).startsWith("/uploads/").endsWith(".jpg");
        assertThat(Files.exists(folder.resolve(url.substring("/uploads/".length())))).isTrue();
    }

    @Test
    void readsTheKindOfFileFromItsBytesNotItsName() {
        UploadService service = new UploadService(folder.toString(), 1024);

        assertThatThrownBy(() -> service.store(new MockMultipartFile("file", "x.jpg", "image/jpeg", "<script>".getBytes())))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    void refusesAnEmptyOrTooBigFile() {
        UploadService service = new UploadService(folder.toString(), 4);

        assertThatThrownBy(() -> service.store(new MockMultipartFile("file", "x.jpg", "image/jpeg", new byte[0])))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> service.store(new MockMultipartFile("file", "x.jpg", "image/jpeg", JPEG)))
                .isInstanceOf(BadRequestException.class);
    }
}
