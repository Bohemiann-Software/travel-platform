package com.travelplatform.service.recommendation;

import java.util.HashMap;
import java.util.Map;
import java.util.function.ToDoubleFunction;

/**
 * Sparse vectors as maps from a feature name ("city:rome", "price:3", "amenity:POOL") to a number.
 * A missing feature counts as 0.
 */
final class Vectors {

    private Vectors() {
    }

    /** Reuse the same profile norm for every candidate. A zero vector has similarity zero. */
    static ToDoubleFunction<Map<String, Double>> cosineTo(Map<String, Double> profile) {
        double profileNorm = norm(profile);
        return item -> {
            double denominator = profileNorm * norm(item);
            return denominator == 0 ? 0 : dot(profile, item) / denominator;
        };
    }

    private static double dot(Map<String, Double> a, Map<String, Double> b) {
        Map<String, Double> small = a.size() <= b.size() ? a : b;
        Map<String, Double> large = small == a ? b : a;
        double sum = 0;
        for (Map.Entry<String, Double> e : small.entrySet()) {
            Double other = large.get(e.getKey());
            if (other != null) {
                sum += e.getValue() * other;
            }
        }
        return sum;
    }

    private static double norm(Map<String, Double> v) {
        double sum = 0;
        for (double x : v.values()) {
            sum += x * x;
        }
        return Math.sqrt(sum);
    }

    /** The vector scaled to length 1; empty if it is all zeros. */
    static Map<String, Double> unit(Map<String, Double> v) {
        return scaled(v, 1.0);
    }

    /** The vector scaled to the given length; empty if it is all zeros. */
    static Map<String, Double> scaled(Map<String, Double> v, double length) {
        double n = norm(v);
        Map<String, Double> result = new HashMap<>();
        if (n == 0) {
            return result;
        }
        v.forEach((k, x) -> result.put(k, x * length / n));
        return result;
    }

    /** Adds {@code factor * source} to {@code target}. */
    static void addScaled(Map<String, Double> target, Map<String, Double> source, double factor) {
        source.forEach((k, x) -> target.merge(k, x * factor, Double::sum));
    }

    /**
     * A level 1-5 as a "soft" one-hot vector: the level itself gets 1, its neighbours get 0.5.
     * So level 3 vs 4 has cosine 2/3 instead of 0: a nearby price still counts partly.
     */
    static Map<String, Double> softLevel(String block, int level) {
        Map<String, Double> v = new HashMap<>();
        v.put(block + ":" + level, 1.0);
        if (level - 1 >= 1) {
            v.put(block + ":" + (level - 1), 0.5);
        }
        if (level + 1 <= 5) {
            v.put(block + ":" + (level + 1), 0.5);
        }
        return v;
    }
}
