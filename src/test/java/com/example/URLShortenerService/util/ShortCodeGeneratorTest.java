package com.example.URLShortenerService.util;

import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ShortCodeGeneratorTest {

    private final ShortCodeGenerator generator = new ShortCodeGenerator();

    @Test
    void codeIsExactlySixCharactersLong() {
        assertEquals(6, generator.generate().length());
    }

    @Test
    void codeContainsOnlyBase62Characters() {
        for (int i = 0; i < 100; i++) {
            String code = generator.generate();
            assertTrue(code.matches("[a-zA-Z0-9]{6}"),
                    "Expected Base62 characters but got: " + code);
        }
    }

    @Test
    void twoConsecutiveCodesAreDifferent() {
        assertNotEquals(generator.generate(), generator.generate());
    }

    @Test
    void generatesLargelyUniqueCodesAcrossManyDraws() {
        Set<String> codes = new HashSet<>();
        int draws = 5_000;

        for (int i = 0; i < draws; i++) {
            codes.add(generator.generate());
        }

        // 62^6 is ~56.8 billion, so 5,000 random draws should almost never collide.
        assertTrue(codes.size() > draws - 5,
                "Too many collisions: " + (draws - codes.size()) + " duplicates in " + draws + " draws");
    }
}
