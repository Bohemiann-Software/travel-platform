package com.travelplatform.service.recommendation;

import com.travelplatform.entity.TravelStyle;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

/**
 * Hand-computed rankings for FR-43. Weights: city 1, price 1, amenities 1, stars 0.5, trip length 0.5.
 */
class RecommenderTest {

    private static final double EPS = 1e-4;

    private final Recommender recommender = new Recommender();

    private static UserProfile preferences(Set<String> cities, Integer budget, TravelStyle style, Set<String> amenities) {
        return new UserProfile(cities, budget, style, amenities, List.of(), List.of());
    }

    private static HotelFeatures hotel(long id, String city, Integer price, Integer stars, String... amenities) {
        return new HotelFeatures(id, city, price, stars, Set.of(amenities));
    }

    private static PackageFeatures pkg(long id, String destination, String pricePerPerson, int days, boolean active) {
        return new PackageFeatures(id, destination, new BigDecimal(pricePerPerson), days, Set.of(), active);
    }

    @Test
    void defaultLimitIsFiveForBothCatalogs() {
        List<HotelFeatures> hotels = new ArrayList<>();
        List<PackageFeatures> packages = new ArrayList<>();
        for (int id = 6; id >= 1; id--) {
            hotels.add(hotel(id, "Rome", 3, 4));
            packages.add(pkg(id, "Rome", "300", 2, true));
        }
        UserProfile user = preferences(Set.of("Rome"), null, null, Set.of());
        assertThat(recommender.recommendHotels(user, hotels, Map.of()))
                .extracting(Recommendation::id).containsExactly(1L, 2L, 3L, 4L, 5L);
        assertThat(recommender.recommendPackages(UserProfile.empty(), packages, Map.of()))
                .extracting(Recommendation::id).containsExactly(1L, 2L, 3L, 4L, 5L);
    }

    @Nested
    @DisplayName("vector maths")
    class VectorMaths {
        private double cosineOf(Map<String, Double> a, Map<String, Double> b) {
            return Vectors.cosineTo(a).applyAsDouble(b);
        }

        @Test
        @DisplayName("cosine of equal, orthogonal and zero vectors")
        void cosine() {
            assertThat(cosineOf(Map.of("a", 2.0), Map.of("a", 5.0))).isCloseTo(1.0, within(EPS));
            assertThat(cosineOf(Map.of("a", 1.0), Map.of("b", 1.0))).isZero();
            assertThat(cosineOf(Map.of(), Map.of("a", 1.0))).isZero();
            assertThat(cosineOf(Map.of("a", 1.0, "b", 1.0), Map.of("a", 1.0))).isCloseTo(0.7071, within(EPS));
        }

        @Test
        @DisplayName("neighbouring price levels count partly: 3 vs 3 = 1, 3 vs 4 = 2/3, 3 vs 5 = 0.1826, 1 vs 2 = 0.7303")
        void softLevels() {
            assertThat(cosineOf(Vectors.softLevel("p", 3), Vectors.softLevel("p", 3))).isCloseTo(1.0, within(EPS));
            assertThat(cosineOf(Vectors.softLevel("p", 3), Vectors.softLevel("p", 4))).isCloseTo(2.0 / 3, within(EPS));
            // level 5 has one neighbour only: {4: 0.5, 5: 1}, length sqrt(1.25); dot with level 3 = 0.5 * 0.5
            assertThat(cosineOf(Vectors.softLevel("p", 3), Vectors.softLevel("p", 5)))
                    .isCloseTo(0.25 / Math.sqrt(1.5 * 1.25), within(EPS));
            assertThat(cosineOf(Vectors.softLevel("p", 1), Vectors.softLevel("p", 2))).isCloseTo(0.7303, within(EPS));
        }
    }

    @Nested
    @DisplayName("package price levels (fifth of the daily price among active packages)")
    class PackagePriceLevels {

        @Test
        @DisplayName("five packages get levels 1 to 5 by daily price")
        void fivePackages() {
            List<PackageFeatures> packages = List.of(
                    pkg(1, "A", "4000", 5, true),   // 800 per day
                    pkg(2, "B", "3600", 3, true),   // 1200 per day
                    pkg(3, "C", "10500", 7, true),  // 1500 per day
                    pkg(4, "D", "5000", 2, true),   // 2500 per day
                    pkg(5, "E", "16000", 4, true)); // 4000 per day
            PriceLevels levels = new PriceLevels(packages);
            assertThat(packages).extracting(levels::levelOf).containsExactly(1, 2, 3, 4, 5);
        }

        @Test
        @DisplayName("equal daily prices get the same level; inactive packages are not counted")
        void tiesAndInactive() {
            List<PackageFeatures> packages = List.of(
                    pkg(1, "A", "800", 1, true),
                    pkg(2, "B", "1600", 2, true),   // also 800 per day
                    pkg(3, "C", "1500", 1, true),
                    pkg(4, "D", "100", 1, false));  // inactive: ignored
            PriceLevels levels = new PriceLevels(packages);
            assertThat(packages).extracting(levels::levelOf).containsExactly(1, 1, 4, 1);
        }

        @Test
        void historicalPricesAboveTheEntireCatalogStayWithinFiveLevels() {
            PriceLevels levels = new PriceLevels(List.of(pkg(1, "A", "800", 1, true)));
            assertThat(levels.levelOf(pkg(2, "B", "2000", 2, false))).isEqualTo(5);
            assertThat(levels.levelOf(pkg(3, "B", "2000", 0, true))).isNull();
        }

        @Test
        void distinctDailyPricesAreNotRoundedToTheSameValue() {
            var cheap = pkg(1, "A", "600.01", 60, true);
            var expensive = pkg(2, "B", "590.01", 59, true);
            PriceLevels levels = new PriceLevels(List.of(expensive, cheap));
            assertThat(levels.levelOf(cheap)).isEqualTo(1);
            assertThat(levels.levelOf(expensive)).isEqualTo(3);
        }
    }

    @Nested
    @DisplayName("hotel ranking")
    class Hotels {

        @Test
        @DisplayName("worked example: Rome / budget 3 / pool user; hotel A scores 0.8354, hotel B 0.5143")
        void workedExample() {
            UserProfile user = preferences(Set.of("Rome"), 3, null, Set.of("POOL"));
            HotelFeatures a = hotel(1, "Rome", 3, 4, "POOL", "WIFI");
            HotelFeatures b = hotel(2, "Paris", 4, 4, "POOL");

            List<Recommendation> result = recommender.recommendHotels(user, List.of(b, a), Map.of(), 10);

            assertThat(result).extracting(Recommendation::id).containsExactly(1L, 2L);
            assertThat(result.get(0).score()).isCloseTo(0.8354, within(EPS));
            assertThat(result.get(1).score()).isCloseTo(0.5143, within(EPS));
            assertThat(result).allMatch(Recommendation::personalised);
        }

        @Test
        @DisplayName("equal scores are ordered by id")
        void tiesById() {
            UserProfile user = preferences(Set.of("Rome"), null, null, Set.of());
            List<Recommendation> result = recommender.recommendHotels(user,
                    List.of(hotel(5, "Rome", 2, 3), hotel(2, "Rome", 2, 3), hotel(9, "Rome", 2, 3)), Map.of(), 10);
            assertThat(result).extracting(Recommendation::id).containsExactly(2L, 5L, 9L);
        }

        @Test
        @DisplayName("the same data always gives the same result")
        void deterministic() {
            UserProfile user = preferences(Set.of("Rome", "Paris"), 2, TravelStyle.FAMILY, Set.of("WIFI"));
            List<HotelFeatures> hotels = List.of(hotel(3, "Paris", 2, 4, "POOL"), hotel(1, "Rome", 5, 5, "WIFI"),
                    hotel(2, "Oslo", 2, 3, "PARKING"));
            List<HotelFeatures> reversed = new ArrayList<>(hotels);
            Collections.reverse(reversed);
            assertThat(recommender.recommendHotels(user, hotels, Map.of(), 10))
                    .isEqualTo(recommender.recommendHotels(user, reversed, Map.of(), 10));
        }

        @Test
        @DisplayName("zero user vector: preferences with nothing usable fall back to the cold-start order")
        void zeroUserVector() {
            UserProfile user = preferences(Set.of(), null, TravelStyle.CULTURE, Set.of()); // CULTURE has no hints
            List<Recommendation> result = recommender.recommendHotels(user,
                    List.of(hotel(1, "Oslo", null, null), hotel(2, "Rome", 3, 4)), Map.of(), 10);
            assertThat(result).extracting(Recommendation::id).containsExactly(2L, 1L);
            assertThat(result).noneMatch(Recommendation::personalised);
        }

        @Test
        @DisplayName("zero item vector: a hotel with no features scores 0 (never NaN) and comes last")
        void zeroItemVector() {
            UserProfile user = preferences(Set.of("Rome"), 3, null, Set.of());
            List<Recommendation> result = recommender.recommendHotels(user,
                    List.of(hotel(1, null, null, null), hotel(2, "Oslo", 3, null)), Map.of(), 10);
            assertThat(result).extracting(Recommendation::id).containsExactly(2L, 1L);
            assertThat(result.get(1).score()).isZero();
            assertThat(result).allSatisfy(r -> assertThat(r.score()).isNotNaN());
        }

        @Test
        @DisplayName("items with nothing in common are filled in by popularity and not marked as personal")
        void noSimilarityIsFilledWithPopularItems() {
            UserProfile user = preferences(Set.of("Rome"), null, null, Set.of());
            List<Recommendation> result = recommender.recommendHotels(user,
                    List.of(hotel(1, "Oslo", 3, 5), hotel(2, "Paris", 3, 3), hotel(3, "Rome", 3, 3)),
                    Map.of(2L, 7.0), 10);
            assertThat(result).extracting(Recommendation::id).containsExactly(3L, 2L, 1L);
            assertThat(result).extracting(Recommendation::personalised).containsExactly(true, false, false);
            assertThat(recommender.recommendHotels(user, List.of(hotel(1, "Oslo", 3, 5)), Map.of(), 10))
                    .noneMatch(Recommendation::personalised);
        }

        @Test
        @DisplayName("popularity is read only when there is room left after the personal matches")
        void popularityIsReadOnlyWhenNeeded() {
            UserProfile user = preferences(Set.of("Rome"), null, null, Set.of());
            assertThat(recommender.recommendHotels(user, List.of(hotel(1, "Rome", 3, 3), hotel(2, "Oslo", 3, 3)),
                    () -> { throw new AssertionError("not needed"); }, 1)).hasSize(1);
        }

        @ParameterizedTest
        @CsvSource({"Diyarbakır,Diyarbakir", "Tromso,Tromsø", "'Rome, Italy',Rome", "İSTANBUL,istanbul"})
        @DisplayName("the same city matches in other spellings and with a country after a comma")
        void citySpellings(String preferred, String stored) {
            assertThat(recommender.recommendHotels(preferences(Set.of(preferred), null, null, Set.of()),
                    List.of(hotel(1, "Oslo", null, null), hotel(2, stored, null, null)), Map.of(), 1))
                    .singleElement().satisfies(r -> {
                        assertThat(r.id()).isEqualTo(2L);
                        assertThat(r.score()).isEqualTo(1);
                    });
        }

        @Test
        @DisplayName("travel style RELAX prefers spa and pool hotels")
        void travelStyleHints() {
            UserProfile user = preferences(Set.of(), null, TravelStyle.RELAX, Set.of());
            List<Recommendation> result = recommender.recommendHotels(user,
                    List.of(hotel(1, "Rome", 3, 4, "WIFI"), hotel(2, "Rome", 3, 4, "SPA", "POOL")), Map.of(), 10);
            assertThat(result).extracting(Recommendation::id).containsExactly(2L, 1L);
        }

        @Test
        void explicitAmenityOutweighsStyleHintsAndPopularity() {
            UserProfile user = preferences(Set.of(), null, TravelStyle.BUSINESS, Set.of("POOL"));
            var ranked = recommender.recommendHotels(user, List.of(
                    hotel(1, "Rome", 3, 4, "WIFI"), hotel(2, "Rome", 3, 4, "POOL")), Map.of(1L, 99.0));
            assertThat(ranked).extracting(Recommendation::id).containsExactly(2L, 1L);
            assertThat(ranked.get(0).score()).isCloseTo(2 * ranked.get(1).score(), within(EPS));
        }

        @Test
        void packageHistorySharesCityAndAmenitiesButNotPriceOrItemIdWithHotels() {
            var trip = new PackageFeatures(1, "Paris", new BigDecimal("300"), 3, Set.of("POOL"), true);
            UserProfile user = new UserProfile(Set.of(), null, null, Set.of(), List.of(), List.of(trip));
            var ranked = recommender.recommendHotels(user, List.of(
                    hotel(1, "Paris", 5, null, "POOL"), hotel(2, "Rome", 1, null, "SPA")), Map.of());
            assertThat(ranked).extracting(Recommendation::id).containsExactly(1L, 2L);
            assertThat(ranked.get(1).score()).isZero();
        }

        @Test
        @DisplayName("city names match regardless of case and the Turkish dotted I")
        void cityNormalised() {
            UserProfile user = preferences(Set.of("İstanbul"), null, null, Set.of());
            List<Recommendation> result = recommender.recommendHotels(user,
                    List.of(hotel(1, "Ankara", 3, 3), hotel(2, " istanbul ", 3, 3)), Map.of(), 10);
            assertThat(result.get(0).id()).isEqualTo(2L);
            assertThat(result.get(0).score()).isGreaterThan(0);
        }

        @Test
        @DisplayName("booking history: preferences 60 %, history 40 % (Rome 0.8321, Paris 0.5547); booked hotel left out")
        void historyWeighting() {
            HotelFeatures booked = hotel(10, "Paris", null, null);
            UserProfile user = new UserProfile(Set.of("Rome"), null, null, Set.of(), List.of(booked), List.of());

            List<Recommendation> result = recommender.recommendHotels(user,
                    List.of(booked, hotel(1, "Rome", null, null), hotel(2, "Paris", null, null)), Map.of(), 10);

            assertThat(result).extracting(Recommendation::id).containsExactly(1L, 2L);
            assertThat(result.get(0).score()).isCloseTo(0.6 / Math.sqrt(0.52), within(EPS));
            assertThat(result.get(1).score()).isCloseTo(0.4 / Math.sqrt(0.52), within(EPS));
        }

        @Test
        @DisplayName("history alone (no preferences) is enough to personalise")
        void historyOnly() {
            UserProfile user = new UserProfile(Set.of(), null, null, Set.of(),
                    List.of(hotel(10, "Rome", 2, 3)), List.of());
            List<Recommendation> result = recommender.recommendHotels(user,
                    List.of(hotel(1, "Paris", 2, 3), hotel(2, "Rome", 2, 3)), Map.of(), 10);
            assertThat(result).extracting(Recommendation::id).containsExactly(2L, 1L);
            assertThat(result).allMatch(Recommendation::personalised);
        }

        @Test
        @DisplayName("cold start: popularity first, then stars, then id; marked as not personalised")
        void coldStart() {
            UserProfile empty = preferences(Set.of(), null, null, Set.of());
            List<HotelFeatures> hotels = List.of(hotel(1, "A", 3, 5), hotel(2, "B", 3, 3),
                    hotel(3, "C", 3, 2), hotel(4, "D", 3, null));

            assertThat(recommender.recommendHotels(empty, hotels, Map.of(3L, 10.0), 10))
                    .extracting(Recommendation::id).containsExactly(3L, 1L, 2L, 4L);
            List<Recommendation> noPopularity = recommender.recommendHotels(empty, hotels, Map.of(), 10);
            assertThat(noPopularity).extracting(Recommendation::id).containsExactly(1L, 2L, 3L, 4L);
            assertThat(noPopularity).noneMatch(Recommendation::personalised);
        }

        @Test
        @DisplayName("the limit is respected; no candidates or limit 0 give an empty list")
        void limits() {
            UserProfile user = preferences(Set.of("Rome"), null, null, Set.of());
            List<HotelFeatures> hotels = List.of(hotel(1, "Rome", 1, 1), hotel(2, "Rome", 1, 1), hotel(3, "Rome", 1, 1));
            assertThat(recommender.recommendHotels(user, hotels, Map.of(), 2)).hasSize(2);
            assertThat(recommender.recommendHotels(user, hotels, Map.of(), 0)).isEmpty();
            assertThat(recommender.recommendHotels(user, List.of(), Map.of(), 5)).isEmpty();
        }
    }

    @Nested
    @DisplayName("package ranking")
    class Packages {

        @Test
        @DisplayName("budget 1 and Antalya: the cheap Antalya package wins; budget 5 prefers the expensive one")
        void budgetAndDestination() {
            List<PackageFeatures> packages = List.of(
                    pkg(1, "Antalya", "4000", 5, true),    // 800/day  -> level 1 (of 3 active: 1, 2, 4)
                    pkg(2, "Antalya", "21000", 7, true),   // 3000/day -> level 4
                    pkg(3, "Rome", "4500", 3, true));      // 1500/day -> level 2

            assertThat(recommender.recommendPackages(preferences(Set.of("Antalya"), 1, null, Set.of()),
                    packages, Map.of(), 10)).extracting(Recommendation::id).containsExactly(1L, 2L, 3L);
            assertThat(recommender.recommendPackages(preferences(Set.of("Antalya"), 5, null, Set.of()),
                    packages, Map.of(), 10)).extracting(Recommendation::id).containsExactly(2L, 1L, 3L);
        }

        @Test
        void bookedPackageIsExcludedButStillContributesToThePriceDistribution() {
            var booked = pkg(1, "Rome", "100", 1, true);
            UserProfile user = new UserProfile(Set.of(), 2, null, Set.of(), List.of(), List.of(booked));
            var ranked = recommender.recommendPackages(user, List.of(booked,
                    pkg(2, "Rome", "200", 1, true), pkg(3, "Rome", "300", 1, true)), Map.of());
            assertThat(ranked).extracting(Recommendation::id).containsExactly(2L, 3L);
            assertThat(ranked).allMatch(Recommendation::personalised);
        }

        @Test
        @DisplayName("an inactive package is never recommended, even when it matches best")
        void inactiveNeverRecommended() {
            UserProfile user = preferences(Set.of("Antalya"), 1, null, Set.of());
            List<Recommendation> result = recommender.recommendPackages(user,
                    List.of(pkg(1, "Antalya", "800", 1, false), pkg(2, "Rome", "5000", 1, true)), Map.of(), 10);
            assertThat(result).extracting(Recommendation::id).containsExactly(2L);
        }

        @Test
        @DisplayName("all packages inactive: empty list (also for cold start)")
        void allInactive() {
            List<PackageFeatures> packages = List.of(pkg(1, "A", "800", 1, false), pkg(2, "B", "900", 1, false));
            assertThat(recommender.recommendPackages(preferences(Set.of("A"), 1, null, Set.of()),
                    packages, Map.of(), 10)).isEmpty();
            assertThat(recommender.recommendPackages(preferences(Set.of(), null, null, Set.of()),
                    packages, Map.of(), 10)).isEmpty();
        }

        @Test
        @DisplayName("packages with nothing in common follow the matches, most popular first")
        void noSimilarityIsFilledWithPopularPackages() {
            List<Recommendation> result = recommender.recommendPackages(preferences(Set.of("Rome"), null, null, Set.of()),
                    List.of(pkg(1, "Oslo", "800", 1, true), pkg(2, "Paris", "800", 1, true),
                            pkg(3, "Rome", "800", 1, true)), Map.of(2L, 4.0), 10);
            assertThat(result).extracting(Recommendation::id).containsExactly(3L, 2L, 1L);
            assertThat(result).extracting(Recommendation::personalised).containsExactly(true, false, false);
        }

        @Test
        @DisplayName("cold start for packages: popularity first, then id")
        void coldStart() {
            List<PackageFeatures> packages = List.of(pkg(3, "A", "800", 1, true), pkg(1, "B", "900", 1, true),
                    pkg(2, "C", "700", 1, true));
            assertThat(recommender.recommendPackages(preferences(Set.of(), null, null, Set.of()),
                    packages, Map.of(2L, 4.5), 10)).extracting(Recommendation::id).containsExactly(2L, 1L, 3L);
        }

        @Test
        @DisplayName("trip length from booked packages: a past 10-day trip favours long packages")
        void durationFromHistory() {
            UserProfile user = new UserProfile(Set.of(), null, null, Set.of(), List.of(),
                    List.of(pkg(99, "X", "10000", 10, false)));
            List<Recommendation> result = recommender.recommendPackages(user,
                    List.of(pkg(1, "Y", "3000", 3, true), pkg(2, "Z", "9000", 9, true)), Map.of(), 10);
            assertThat(result.get(0).id()).isEqualTo(2L);
        }
    }
}
