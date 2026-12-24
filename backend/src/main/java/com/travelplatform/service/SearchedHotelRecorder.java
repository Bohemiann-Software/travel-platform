package com.travelplatform.service;

import jakarta.annotation.PreDestroy;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/**
 * Stores the hotels of a search page after the search has answered, so the recommendations have hotels to rank even
 * before anyone books one (FR-44).
 *
 * It runs on one thread of its own. The search therefore neither waits for the writes nor fails with them, a request
 * never needs a second database connection, and two equal searches cannot insert the same hotel at the same moment.
 * If too many pages are waiting, the newest is dropped: the next search of that city brings the same hotels again.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class SearchedHotelRecorder {

    private static final int MAX_WAITING_PAGES = 100;

    private final HotelCatalogService catalog;
    private final ThreadPoolExecutor worker = new ThreadPoolExecutor(1, 1, 0, TimeUnit.SECONDS,
            new ArrayBlockingQueue<>(MAX_WAITING_PAGES), task -> {
                Thread thread = new Thread(task, "searched-hotels");
                thread.setDaemon(true);
                return thread;
            }, new ThreadPoolExecutor.DiscardPolicy());

    public void record(List<HotelCatalogService.Entry> entries) {
        if (entries.isEmpty()) {
            return;
        }
        worker.execute(() -> {
            try {
                catalog.storeAll(entries);
            } catch (RuntimeException e) {
                log.warn("{} searched hotels could not be stored: {}", entries.size(), e.getMessage());
            }
        });
    }

    @PreDestroy
    void stop() throws InterruptedException {
        worker.shutdown();
        if (!worker.awaitTermination(5, TimeUnit.SECONDS)) {
            worker.shutdownNow();
        }
    }
}
