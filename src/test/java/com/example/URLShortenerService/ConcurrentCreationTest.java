package com.example.URLShortenerService;

import com.example.URLShortenerService.entity.ShortUrl;
import com.example.URLShortenerService.repository.ShortUrlRepository;
import com.example.URLShortenerService.service.UrlShortenerService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Verifies that the service is safe when many requests for the same URL arrive
 * at the same instant. Without the unique constraint on {@code original_url}
 * combined with the catch-and-recover logic, this test would create N rows.
 */
@SpringBootTest
@ActiveProfiles("test")
class ConcurrentCreationTest {

    private static final int THREADS = 8;

    @Autowired
    private UrlShortenerService service;

    @Autowired
    private ShortUrlRepository repository;

    @BeforeEach
    void cleanDatabase() {
        repository.deleteAll();
    }

    @Test
    @Timeout(60)
    void concurrentRequestsForTheSameUrlCreateExactlyOneRow() throws Exception {
        String url = "https://example.com/concurrent-race";

        ExecutorService pool = Executors.newFixedThreadPool(THREADS);
        CountDownLatch startGate = new CountDownLatch(1);
        CountDownLatch finished = new CountDownLatch(THREADS);
        List<Future<ShortUrl>> results = new ArrayList<>();

        try {
            for (int i = 0; i < THREADS; i++) {
                results.add(pool.submit(() -> {
                    startGate.await();          // line everyone up...
                    try {
                        return service.createShortUrl(url);
                    } finally {
                        finished.countDown();
                    }
                }));
            }

            startGate.countDown();              // ...then fire them all at once
            assertTrue(finished.await(45, TimeUnit.SECONDS), "Workers did not finish in time");
        } finally {
            pool.shutdownNow();
        }

        Set<String> distinctCodes = new HashSet<>();
        for (Future<ShortUrl> result : results) {
            distinctCodes.add(result.get().getShortCode());
        }

        assertEquals(1, repository.count(),
                "Concurrent submissions of the same URL must produce exactly one row");
        assertEquals(1, distinctCodes.size(),
                "All concurrent callers must receive the same short code");
    }

    @Test
    @Timeout(60)
    void concurrentRequestsForDifferentUrlsAllSucceed() throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(THREADS);
        CountDownLatch startGate = new CountDownLatch(1);
        CountDownLatch finished = new CountDownLatch(THREADS);
        List<Future<ShortUrl>> results = new ArrayList<>();

        try {
            for (int i = 0; i < THREADS; i++) {
                final int index = i;
                results.add(pool.submit(() -> {
                    startGate.await();
                    try {
                        return service.createShortUrl("https://example.com/distinct/" + index);
                    } finally {
                        finished.countDown();
                    }
                }));
            }

            startGate.countDown();
            assertTrue(finished.await(45, TimeUnit.SECONDS), "Workers did not finish in time");
        } finally {
            pool.shutdownNow();
        }

        Set<String> distinctCodes = new HashSet<>();
        for (Future<ShortUrl> result : results) {
            distinctCodes.add(result.get().getShortCode());
        }

        assertEquals(THREADS, repository.count());
        assertEquals(THREADS, distinctCodes.size());
    }
}
