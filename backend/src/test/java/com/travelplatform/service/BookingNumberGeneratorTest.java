package com.travelplatform.service;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class BookingNumberGeneratorTest {

    private final BookingNumberGenerator generator = new BookingNumberGenerator();

    @Test
    @DisplayName("next returns PRN- followed by 6 characters without look-alikes (no I, O, 0, 1)")
    void next_matchesPattern() {
        for (int i = 0; i < 100; i++) {
            assertThat(generator.next()).matches("^PRN-[A-HJ-NP-Z2-9]{6}$");
        }
    }

    @Test
    @DisplayName("next does not return the same value every time")
    void next_variesAcrossCalls() {
        Set<String> values = new HashSet<>();
        for (int i = 0; i < 50; i++) {
            values.add(generator.next());
        }

        assertThat(values.size()).isGreaterThan(1);
    }
}
