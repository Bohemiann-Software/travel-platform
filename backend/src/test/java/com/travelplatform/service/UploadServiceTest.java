package com.travelplatform.service;

import com.travelplatform.entity.UploadedPicture;
import com.travelplatform.exception.BadRequestException;
import com.travelplatform.exception.ResourceNotFoundException;
import com.travelplatform.repository.UploadedPictureRepository;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mock.web.MockMultipartFile;

import java.time.Clock;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class UploadServiceTest {

    private static final byte[] JPEG = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0, 16, 'J', 'F', 'I', 'F'};

    private final UploadedPictureRepository pictures = mock(UploadedPictureRepository.class);

    private UploadService service(long maxBytes) {
        return new UploadService(pictures, () -> 7L, Clock.systemUTC(), maxBytes, 2, 100);
    }

    private static MockMultipartFile picture() {
        return new MockMultipartFile("file", "x.png", "image/png", JPEG);
    }

    @Test
    void keepsAPictureAndAnswersWithItsAddress() {
        String url = service(1024).store(picture());

        ArgumentCaptor<UploadedPicture> saved = ArgumentCaptor.forClass(UploadedPicture.class);
        verify(pictures).save(saved.capture());
        assertThat(url).isEqualTo("/uploads/" + saved.getValue().getName()).endsWith(".jpg");
        assertThat(saved.getValue().getContentType()).isEqualTo("image/jpeg");
        assertThat(saved.getValue().getData()).isEqualTo(JPEG);
        assertThat(saved.getValue().getOwnerId()).isEqualTo(7);
    }

    @Test
    void readsTheKindOfFileFromItsBytesNotItsName() {
        assertThatThrownBy(() -> service(1024)
                .store(new MockMultipartFile("file", "x.jpg", "image/jpeg", "<script>".getBytes())))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    void refusesAnEmptyOrTooBigFile() {
        assertThatThrownBy(() -> service(4).store(new MockMultipartFile("file", "x.jpg", "image/jpeg", new byte[0])))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> service(4).store(picture())).isInstanceOf(BadRequestException.class);
    }

    @Test
    void limitsThePicturesOfOneTravellerButNotOfAnAdmin() {
        when(pictures.countByOwnerId(7L)).thenReturn(1L);
        assertThat(service(1024).storeForTraveller(picture())).startsWith("/uploads/");

        when(pictures.countByOwnerId(7L)).thenReturn(2L);
        assertThatThrownBy(() -> service(1024).storeForTraveller(picture()))
                .isInstanceOf(BadRequestException.class).hasMessageContaining("2 pictures at most");
        assertThat(service(1024).store(picture())).startsWith("/uploads/");
    }

    @Test
    void refusesAPictureWhenTheRoomForAllPicturesIsUsedUp() {
        when(pictures.totalBytes()).thenReturn(95L);

        assertThatThrownBy(() -> service(1024).store(picture()))
                .isInstanceOf(BadRequestException.class).hasMessageContaining("no room");
        verify(pictures, never()).save(any());
    }

    @Test
    void anUnknownPictureIsNotFound() {
        assertThatThrownBy(() -> service(1024).load("missing.jpg")).isInstanceOf(ResourceNotFoundException.class);
    }
}
