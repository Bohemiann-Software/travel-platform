package com.travelplatform.service.recommendation;

/**
 * One recommended hotel or package.
 *
 * @param score        cosine similarity above 0 up to 1 when personalised; otherwise the popularity value
 * @param personalised true if ranked by similarity to the user; false for an item shown because it is popular
 */
public record Recommendation(long id, double score, boolean personalised) {
}
