package com.example.URLShortenerService;

import com.example.URLShortenerService.repository.ShortUrlRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class UrlFlowIntegrationTest {

    private static final Pattern SHORT_CODE_PATTERN = Pattern.compile("/([a-zA-Z0-9]{6})<");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ShortUrlRepository repository;

    @BeforeEach
    void cleanDatabase() {
        repository.deleteAll();
    }

    @Test
    void homePageRendersTheForm() throws Exception {
        mockMvc.perform(get("/"))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Enter URL to shorten")));
    }

    @Test
    void shorteningAUrlThenVisitingItRedirectsToTheOriginal() throws Exception {
        String originalUrl = "https://example.com/integration/flow";

        String body = mockMvc.perform(post("/shorten").param("url", originalUrl))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        String shortCode = extractShortCode(body);
        assertNotNull(shortCode, "Response did not contain a short code:\n" + body);
        assertEquals(1, repository.count(), "Expected exactly one row after shortening");

        mockMvc.perform(get("/" + shortCode))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl(originalUrl));
    }

    @Test
    void submittingTheSameUrlTwiceReturnsTheSameShortCode() throws Exception {
        String originalUrl = "https://example.com/idempotent";

        String first = extractShortCode(mockMvc.perform(post("/shorten").param("url", originalUrl))
                .andReturn().getResponse().getContentAsString());
        String second = extractShortCode(mockMvc.perform(post("/shorten").param("url", originalUrl))
                .andReturn().getResponse().getContentAsString());

        assertNotNull(first);
        assertEquals(first, second);
        assertEquals(1, repository.count(), "Duplicate submission must not create a second row");
    }

    @Test
    void invalidUrlShowsAValidationErrorAndCreatesNoRow() throws Exception {
        mockMvc.perform(post("/shorten").param("url", "not-a-real-url"))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Invalid URL format")));

        assertEquals(0, repository.count());
    }

    @Test
    void unknownShortCodeReturns404() throws Exception {
        mockMvc.perform(get("/zzzzzz"))
                .andExpect(status().isNotFound());
    }

    private String extractShortCode(String html) {
        Matcher matcher = SHORT_CODE_PATTERN.matcher(html);
        return matcher.find() ? matcher.group(1) : null;
    }
}
