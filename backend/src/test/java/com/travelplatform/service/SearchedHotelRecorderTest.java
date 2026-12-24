package com.travelplatform.service;

import com.travelplatform.service.gateway.model.HotelOffer;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

class SearchedHotelRecorderTest {

    private final HotelCatalogService catalog = mock(HotelCatalogService.class);
    private final SearchedHotelRecorder recorder = new SearchedHotelRecorder(catalog);
    private final List<HotelCatalogService.Entry> page = List.of(new HotelCatalogService.Entry(
            new HotelOffer("MOCK", "a", "Inn", "Izmir", "TR", null, null, null, null, null, null, Set.of(), null),
            Set.of(), null));

    @Test
    @DisplayName("a page that cannot be stored neither fails the search nor stops the next page")
    void survivesAFailure() throws InterruptedException {
        doThrow(new IllegalStateException("db down")).doNothing().when(catalog).storeAll(any());

        assertThatCode(() -> {
            recorder.record(page);
            recorder.record(page);
        }).doesNotThrowAnyException();

        verify(catalog, timeout(5000).times(2)).storeAll(page);
        recorder.stop();
        assertThatCode(() -> recorder.record(page)).doesNotThrowAnyException();
    }

    @Test
    @DisplayName("an empty page is not worth a transaction")
    void ignoresAnEmptyPage() throws InterruptedException {
        recorder.record(List.of());
        recorder.stop();
        verifyNoInteractions(catalog);
    }
}
