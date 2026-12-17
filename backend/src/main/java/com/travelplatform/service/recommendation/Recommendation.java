package com.travelplatform.service.recommendation;

/**
 * One recommended hotel or package.
 *
 * @param score        cosine similarity 0..1 when personalised; the popularity value in the cold-start fallback
 * @param personalised true if ranked by similarity to the user; false for the cold-start fallback ("popular")
 */
public record Recommendation(long id, double score, boolean personalised) {
}
