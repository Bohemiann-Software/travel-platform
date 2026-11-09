package com.travelplatform.service;

/**
 * Tells the booking code who the caller is. It is an interface because the real
 * implementation (JWT) does not exist yet; until then a development stub is used.
 */
public interface CurrentUserProvider {

    Long currentUserId();
}
