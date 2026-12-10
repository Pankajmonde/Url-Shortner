package com.example.URLShortenerService.service;

import com.example.URLShortenerService.entity.ShortUrl;
import com.example.URLShortenerService.repository.ShortUrlRepository;
import com.example.URLShortenerService.util.ShortCodeGenerator;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;

import java.time.LocalDateTime;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UrlShortenerServiceTest {

    @Mock
    private ShortUrlRepository repository;

    @Mock
    private ShortCodeGenerator generator;

    @InjectMocks
    private UrlShortenerService service;

    private static final String URL = "https://example.com/very/long/path";

    @Test
    void returnsExistingShortUrlForKnownUrl() {
        ShortUrl existing = new ShortUrl(1L, "abc123", URL, LocalDateTime.now(), null);
        when(repository.findByOriginalUrl(URL)).thenReturn(Optional.of(existing));

        ShortUrl result = service.createShortUrl(URL);

        assertEquals("abc123", result.getShortCode());
        verify(repository, never()).saveAndFlush(any());
    }

    @Test
    void createsNewShortUrlForUnknownUrl() {
        when(repository.findByOriginalUrl(URL)).thenReturn(Optional.empty());
        when(generator.generate()).thenReturn("new123");
        when(repository.findByShortCode("new123")).thenReturn(Optional.empty());
        when(repository.saveAndFlush(any(ShortUrl.class))).thenAnswer(inv -> inv.getArgument(0));

        ShortUrl result = service.createShortUrl(URL);

        assertEquals("new123", result.getShortCode());
        assertEquals(URL, result.getOriginalUrl());
    }

    @Test
    void retriesWithANewCodeWhenTheGeneratedCodeCollides() {
        when(repository.findByOriginalUrl(URL)).thenReturn(Optional.empty());
        when(generator.generate()).thenReturn("dup123", "new456");
        when(repository.findByShortCode("dup123")).thenReturn(Optional.of(new ShortUrl()));
        when(repository.findByShortCode("new456")).thenReturn(Optional.empty());
        when(repository.saveAndFlush(any(ShortUrl.class))).thenAnswer(inv -> inv.getArgument(0));

        ShortUrl result = service.createShortUrl(URL);

        assertEquals("new456", result.getShortCode());
    }

    @Test
    void returnsTheWinningRowWhenAConcurrentInsertHappensFirst() {
        ShortUrl winner = new ShortUrl(7L, "abc123", URL, LocalDateTime.now(), null);

        // First lookup misses, the recovery lookup after the failed INSERT finds it.
        when(repository.findByOriginalUrl(URL))
                .thenReturn(Optional.empty())
                .thenReturn(Optional.of(winner));
        when(generator.generate()).thenReturn("zzz999");
        when(repository.findByShortCode("zzz999")).thenReturn(Optional.empty());
        when(repository.saveAndFlush(any(ShortUrl.class)))
                .thenThrow(new DataIntegrityViolationException("uk_short_urls_original_url"));

        ShortUrl result = service.createShortUrl(URL);

        assertEquals("abc123", result.getShortCode());
    }

    @Test
    void throwsWhenEveryAttemptCollides() {
        when(repository.findByOriginalUrl(URL)).thenReturn(Optional.empty());
        when(generator.generate()).thenReturn("dup123");
        when(repository.findByShortCode("dup123")).thenReturn(Optional.of(new ShortUrl()));

        assertThrows(IllegalStateException.class, () -> service.createShortUrl(URL));
    }

    @Test
    void getOriginalUrlReturnsEmptyForUnknownCode() {
        when(repository.findByShortCode("nope12")).thenReturn(Optional.empty());

        assertEquals(Optional.empty(), service.getOriginalUrl("nope12"));
    }

    @Test
    void getOriginalUrlReturnsTheStoredUrl() {
        ShortUrl stored = new ShortUrl(1L, "abc123", URL, LocalDateTime.now(), null);
        when(repository.findByShortCode("abc123")).thenReturn(Optional.of(stored));

        assertEquals(Optional.of(URL), service.getOriginalUrl("abc123"));
    }
}
