package com.travelplatform.service;

/**
 * Tells the booking code who the caller is. It is an interface so the booking code and its tests
 * do not depend on how authentication works; JwtCurrentUserProvider is the implementation.
 */
public interface CurrentUserProvider {

    Long currentUserId();
}
