package com.travelplatform.service;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class HotelPriceLevelCalculatorTest {

    private final HotelPriceLevelCalculator calculator = new HotelPriceLevelCalculator();

    private static List<BigDecimal> prices(String... values) {
        return Arrays.stream(values).map(BigDecimal::new).toList();
    }

    @Test
    @DisplayName("the example of ER decision 20 gives levels 1 to 5")
    void fivePricesGiveFiveLevels() {
        List<Short> levels = calculator.levels(prices("800", "1200", "1500", "2500", "4000"));

        assertThat(levels).containsExactly((short) 1, (short) 2, (short) 3, (short) 4, (short) 5);
    }

    @Test
    @DisplayName("with ten hotels two share each level")
    void tenPricesSharePairsOfLevels() {
        List<Short> levels = calculator.levels(
                prices("10", "20", "30", "40", "50", "60", "70", "80", "90", "100"));

        assertThat(levels).containsExactly(
                (short) 1, (short) 1, (short) 2, (short) 2, (short) 3,
                (short) 3, (short) 4, (short) 4, (short) 5, (short) 5);
    }

    @Test
    @DisplayName("hotels with the same nightly price get the same level")
    void equalPricesGetEqualLevels() {
        List<Short> levels = calculator.levels(prices("100", "100", "300", "100"));

        assertThat(levels.get(0)).isEqualTo(levels.get(1)).isEqualTo(levels.get(3));
        assertThat(levels.get(2)).isGreaterThan(levels.get(0));
    }

    @Test
    @DisplayName("levels follow the order of the prices and never leave the range 1 to 5")
    void levelsStayInRange() {
        List<Short> levels = calculator.levels(prices("5", "7", "9", "11", "13", "15", "17"));

        assertThat(levels).allSatisfy(level -> assertThat(level).isBetween((short) 1, (short) 5));
        assertThat(levels).isSorted();
    }

    @Test
    @DisplayName("a single hotel is the cheapest of its own result set")
    void singlePriceIsLevelOne() {
        assertThat(calculator.levels(prices("250"))).containsExactly((short) 1);
    }

    @Test
    @DisplayName("a missing price gives a missing level instead of counting as free")
    void nullPriceGivesNullLevel() {
        List<Short> levels = calculator.levels(Arrays.asList(new BigDecimal("100"), null, new BigDecimal("400")));

        assertThat(levels).hasSize(3);
        assertThat(levels.get(1)).isNull();
        assertThat(levels.get(0)).isEqualTo((short) 1);
        // two priced hotels, so the dearer one is 1 + floor(5 * 1 / 2) = 3; the top
        // level is only reached once a result set has at least five prices
        assertThat(levels.get(2)).isEqualTo((short) 3);
    }

    @Test
    @DisplayName("an empty result set has no levels")
    void emptyInput() {
        assertThat(calculator.levels(List.of())).isEmpty();
        assertThat(calculator.levels(null)).isEmpty();
    }
}
