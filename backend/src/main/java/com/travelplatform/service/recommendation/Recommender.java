package com.travelplatform.service.recommendation;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.regex.Pattern;

/**
 * Content-based recommender (FR-43, D-09): ranks hotels or packages by the cosine similarity between each item's
 * feature vector and the user's vector. All data is supplied by the caller.
 *
 * <p>Vectors are built in blocks: city, price level, amenities, stars (hotels), trip length (packages). Each block is
 * scaled to length 1 and then by the square root of its weight, so an item with many amenities does not
 * give that block more influence than its city.
 *
 * <p>The user's vector combines the stored preferences (60 %) and the booked items (40 %) block by block; a block
 * with only one of the two uses it alone. Price, stars and trip length are learned only from bookings of the same
 * kind (hotels for hotels, packages for packages); city and amenities from both.
 *
 * <p>Already booked items and inactive packages are never recommended. Equal scores are ordered by id. Items that
 * have nothing in common with the user are not personal: when there are fewer matches than the limit, the rest is
 * filled with the popular order (most popular first, then for hotels most stars, then id), marked as not
 * personalised. A user whose vector is empty (no usable preferences, no bookings) gets that order alone.
 */
public final class Recommender {

    public static final int DEFAULT_LIMIT = 5;
    private static final double PREFERENCE_SHARE = 0.6;
    private static final double HISTORY_SHARE = 0.4;
    private static final Pattern MARKS = Pattern.compile("\\p{M}+");

    private enum Block {
        CITY(1.0), PRICE(1.0), AMENITY(1.0), STARS(0.5), DURATION(0.5);

        final double weight;

        Block(double weight) {
            this.weight = weight;
        }
    }

    public List<Recommendation> recommendHotels(UserProfile user, List<HotelFeatures> candidates,
                                                Map<Long, Double> popularity) {
        return recommendHotels(user, candidates, popularity, DEFAULT_LIMIT);
    }

    public List<Recommendation> recommendPackages(UserProfile user, List<PackageFeatures> candidates,
                                                  Map<Long, Double> popularity) {
        return recommendPackages(user, candidates, popularity, DEFAULT_LIMIT);
    }

    public List<Recommendation> recommendHotels(UserProfile user, List<HotelFeatures> candidates,
                                                Map<Long, Double> popularity, int limit) {
        return recommendHotels(user, candidates, () -> popularity, limit);
    }

    List<Recommendation> recommendHotels(UserProfile user, List<HotelFeatures> candidates,
                                          Supplier<Map<Long, Double>> fallback, int limit) {
        if (limit <= 0 || candidates.isEmpty()) {
            return List.of();
        }
        Set<Long> booked = ids(user.bookedHotels(), HotelFeatures::id);
        List<HotelFeatures> open = candidates.stream()
                .filter(h -> h.id() != null && !booked.contains(h.id())).toList();
        if (open.isEmpty()) {
            return List.of();
        }

        Map<Block, Map<String, Double>> history = new EnumMap<>(Block.class);
        user.bookedHotels().forEach(h -> addToHistory(history, hotelBlocks(h)));
        user.bookedPackages().forEach(p -> addToHistory(history, sharedBlocks(p.destination(), p.amenityCodes())));
        Map<String, Double> userVector = userVector(user, history);

        return rank(open, HotelFeatures::id, h -> itemVector(hotelBlocks(h)), userVector, limit, fallback,
                Comparator.comparing(HotelFeatures::stars, Comparator.nullsLast(Comparator.reverseOrder())));
    }

    public List<Recommendation> recommendPackages(UserProfile user, List<PackageFeatures> candidates,
                                                  Map<Long, Double> popularity, int limit) {
        return recommendPackages(user, candidates, () -> popularity, limit);
    }

    List<Recommendation> recommendPackages(UserProfile user, List<PackageFeatures> candidates,
                                            Supplier<Map<Long, Double>> fallback, int limit) {
        if (limit <= 0 || candidates.isEmpty()) {
            return List.of();
        }
        Set<Long> booked = ids(user.bookedPackages(), PackageFeatures::id);
        List<PackageFeatures> open = candidates.stream()
                .filter(PackageFeatures::active).filter(p -> !booked.contains(p.id())).toList();
        if (open.isEmpty()) {
            return List.of();
        }

        PriceLevels levels = new PriceLevels(candidates);
        Map<Block, Map<String, Double>> history = new EnumMap<>(Block.class);
        user.bookedPackages().forEach(p -> addToHistory(history, packageBlocks(p, levels)));
        user.bookedHotels().forEach(h -> addToHistory(history, sharedBlocks(h.city(), h.amenityCodes())));
        Map<String, Double> userVector = userVector(user, history);

        return rank(open, PackageFeatures::id, p -> itemVector(packageBlocks(p, levels)), userVector, limit, fallback,
                (a, b) -> 0);
    }

    private static <T> List<Recommendation> rank(List<T> items, Function<T, Long> id,
                                                 Function<T, Map<String, Double>> vector,
                                                 Map<String, Double> userVector, int limit,
                                                 Supplier<Map<Long, Double>> fallback, Comparator<T> equallyPopular) {
        var similarity = Vectors.cosineTo(userVector);
        List<Recommendation> result = new ArrayList<>(items.stream()
                .map(item -> new Recommendation(id.apply(item), round(similarity.applyAsDouble(vector.apply(item))), true))
                .filter(match -> match.score() > 0)
                .sorted(Comparator.comparingDouble(Recommendation::score).reversed().thenComparingLong(Recommendation::id))
                .limit(limit)
                .toList());
        if (result.size() == limit || result.size() == items.size()) {
            return List.copyOf(result);
        }

        Set<Long> matched = ids(result, Recommendation::id);
        Map<Long, Double> popularity = fallback.get();
        Comparator<T> order = Comparator.comparingDouble((T item) -> popularity.getOrDefault(id.apply(item), 0.0))
                .reversed().thenComparing(equallyPopular).thenComparing(id);
        items.stream()
                .filter(item -> !matched.contains(id.apply(item)))
                .sorted(order)
                .limit(limit - result.size())
                .map(item -> new Recommendation(id.apply(item), popularity.getOrDefault(id.apply(item), 0.0), false))
                .forEach(result::add);
        return List.copyOf(result);
    }

    /** Six decimals, so that floating-point noise cannot break a tie between equal items. */
    private static double round(double score) {
        return Math.round(score * 1_000_000d) / 1_000_000d;
    }

    private static Map<String, Double> userVector(UserProfile user, Map<Block, Map<String, Double>> history) {
        Map<Block, Map<String, Double>> preferences = preferenceBlocks(user);
        Map<Block, Map<String, Double>> combined = new EnumMap<>(Block.class);
        for (Block block : Block.values()) {
            Map<String, Double> p = Vectors.unit(preferences.getOrDefault(block, Map.of()));
            Map<String, Double> h = Vectors.unit(history.getOrDefault(block, Map.of()));
            Map<String, Double> mix = new HashMap<>();
            if (!p.isEmpty() && !h.isEmpty()) {
                Vectors.addScaled(mix, p, PREFERENCE_SHARE);
                Vectors.addScaled(mix, h, HISTORY_SHARE);
            } else {
                mix.putAll(p.isEmpty() ? h : p);
            }
            if (!mix.isEmpty()) {
                combined.put(block, mix);
            }
        }
        return itemVector(combined);
    }

    private static Map<Block, Map<String, Double>> preferenceBlocks(UserProfile user) {
        Map<Block, Map<String, Double>> blocks = new EnumMap<>(Block.class);
        Map<String, Double> cities = new HashMap<>();
        user.preferredCities().forEach(c -> {
            String key = cityKey(c);
            if (key != null) {
                cities.put(key, 1.0);
            }
        });
        put(blocks, Block.CITY, cities);
        if (user.budgetLevel() != null) {
            put(blocks, Block.PRICE, Vectors.softLevel("price", user.budgetLevel()));
        }
        Map<String, Double> amenities = new HashMap<>();
        StyleHints.amenitiesFor(user.travelStyle()).forEach(a -> amenities.put(amenityKey(a), StyleHints.HINT_WEIGHT));
        user.preferredAmenities().forEach(a -> amenities.put(amenityKey(a), 1.0));
        put(blocks, Block.AMENITY, amenities);
        return blocks;
    }

    private static void addToHistory(Map<Block, Map<String, Double>> history, Map<Block, Map<String, Double>> item) {
        item.forEach((block, vector) ->
                Vectors.addScaled(history.computeIfAbsent(block, b -> new HashMap<>()), Vectors.unit(vector), 1.0));
    }

    private static Map<Block, Map<String, Double>> sharedBlocks(String location, Set<String> amenities) {
        Map<Block, Map<String, Double>> blocks = new EnumMap<>(Block.class);
        String city = cityKey(location);
        if (city != null) {
            put(blocks, Block.CITY, Map.of(city, 1.0));
        }
        put(blocks, Block.AMENITY, amenityVector(amenities));
        return blocks;
    }

    private static Map<Block, Map<String, Double>> hotelBlocks(HotelFeatures h) {
        var blocks = sharedBlocks(h.city(), h.amenityCodes());
        if (h.priceLevel() != null) {
            put(blocks, Block.PRICE, Vectors.softLevel("price", h.priceLevel()));
        }
        if (h.stars() != null) {
            put(blocks, Block.STARS, Vectors.softLevel("stars", h.stars()));
        }
        return blocks;
    }

    private static Map<Block, Map<String, Double>> packageBlocks(PackageFeatures p, PriceLevels levels) {
        var blocks = sharedBlocks(p.destination(), p.amenityCodes());
        Integer level = levels.levelOf(p);
        if (level != null) {
            put(blocks, Block.PRICE, Vectors.softLevel("price", level));
        }
        String duration = durationBucket(p.durationDays());
        if (duration != null) {
            put(blocks, Block.DURATION, Map.of("duration:" + duration, 1.0));
        }
        return blocks;
    }

    /** Joins the blocks into one vector: each block scaled to length sqrt(weight). */
    private static Map<String, Double> itemVector(Map<Block, Map<String, Double>> blocks) {
        Map<String, Double> vector = new HashMap<>();
        blocks.forEach((block, v) -> vector.putAll(Vectors.scaled(v, Math.sqrt(block.weight))));
        return vector;
    }

    private static Map<String, Double> amenityVector(Set<String> codes) {
        Map<String, Double> v = new HashMap<>();
        codes.forEach(c -> v.put(amenityKey(c), 1.0));
        return v;
    }

    private static void put(Map<Block, Map<String, Double>> blocks, Block block, Map<String, Double> vector) {
        if (!vector.isEmpty()) {
            blocks.put(block, vector);
        }
    }

    /** Trip length bucket: SHORT up to 3 days, MEDIUM 4 to 7, LONG 8 or more. */
    private static String durationBucket(int days) {
        if (days <= 0) {
            return null;
        }
        return days <= 3 ? "SHORT" : days <= 7 ? "MEDIUM" : "LONG";
    }

    /**
     * "  İstanbul " and "istanbul" give the same key: accents removed, lower case. The letters ı and ø have no accent
     * to remove and are replaced. A country after a comma does not count: "Rome, Italy" is "Rome".
     */
    public static String cityKey(String city) {
        if (city == null || city.isBlank()) {
            return null;
        }
        String name = city.split(",", 2)[0].strip();
        String plain = MARKS.matcher(Normalizer.normalize(name, Normalizer.Form.NFD)).replaceAll("")
                .toLowerCase(Locale.ROOT).replace('ı', 'i').replace('ø', 'o');
        return plain.isBlank() ? null : "city:" + plain;
    }

    private static String amenityKey(String code) {
        return "amenity:" + code.strip().toUpperCase(Locale.ROOT);
    }

    private static <T> Set<Long> ids(List<T> items, Function<T, Long> id) {
        Set<Long> result = new HashSet<>();
        items.forEach(i -> result.add(id.apply(i)));
        return result;
    }
}
