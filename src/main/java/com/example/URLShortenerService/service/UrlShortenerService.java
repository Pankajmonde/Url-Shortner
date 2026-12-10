package com.example.URLShortenerService.service;

import com.example.URLShortenerService.entity.ShortUrl;
import com.example.URLShortenerService.repository.ShortUrlRepository;
import com.example.URLShortenerService.util.ShortCodeGenerator;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

@Service
public class UrlShortenerService {

    private final ShortUrlRepository shortUrlRepository;
    private final ShortCodeGenerator shortCodeGenerator;
    private static final int MAX_COLLISION_RETRIES = 10;

    public UrlShortenerService(ShortUrlRepository shortUrlRepository,
                              ShortCodeGenerator shortCodeGenerator) {
        this.shortUrlRepository = shortUrlRepository;
        this.shortCodeGenerator = shortCodeGenerator;
    }

    /**
     * Creates a short URL for the given original URL.
     *
     * <p>This method is intentionally NOT wrapped in a single outer transaction.
     * Each repository call runs in its own transaction so that a failed INSERT
     * (unique constraint violation) can be caught and recovered from without
     * poisoning the surrounding persistence context.</p>
     *
     * <p>Idempotent: the same original URL always maps to the same ShortUrl, even
     * under concurrent requests. Duplicate prevention is enforced by the unique
     * constraint on {@code original_url}.</p>
     *
     * @param originalUrl The original URL to shorten
     * @return The ShortUrl entity (existing or newly created)
     */
    public ShortUrl createShortUrl(String originalUrl) {
        // Fast path: the URL may already have been shortened.
        Optional<ShortUrl> existingUrl = shortUrlRepository.findByOriginalUrl(originalUrl);
        if (existingUrl.isPresent()) {
            return existingUrl.get();
        }

        for (int attempt = 1; attempt <= MAX_COLLISION_RETRIES; attempt++) {
            String shortCode = shortCodeGenerator.generate();

            // Avoid an INSERT we already know will fail.
            if (shortUrlRepository.findByShortCode(shortCode).isPresent()) {
                continue;
            }

            ShortUrl shortUrl = new ShortUrl();
            shortUrl.setOriginalUrl(originalUrl);
            shortUrl.setShortCode(shortCode);

            try {
                // saveAndFlush forces the INSERT now, so a constraint violation
                // surfaces inside this try block instead of at commit time.
                return shortUrlRepository.saveAndFlush(shortUrl);
            } catch (DataIntegrityViolationException ex) {
                // Two possible causes:
                //   1. Another thread inserted the same original URL first.
                //   2. The database caught a short-code collision the check missed.
                Optional<ShortUrl> concurrent = shortUrlRepository.findByOriginalUrl(originalUrl);
                if (concurrent.isPresent()) {
                    return concurrent.get();   // case 1: return the winner
                }
                // case 2: fall through and retry with a new code
            }
        }

        throw new IllegalStateException(
            "Failed to generate a unique short code after " + MAX_COLLISION_RETRIES + " attempts");
    }

    /**
     * Retrieves the original URL for a given short code.
     *
     * @param shortCode The short code to lookup
     * @return Optional containing the original URL if found, empty otherwise
     */
    @Transactional(readOnly = true)
    public Optional<String> getOriginalUrl(String shortCode) {
        return shortUrlRepository.findByShortCode(shortCode)
                .map(ShortUrl::getOriginalUrl);
    }
}
