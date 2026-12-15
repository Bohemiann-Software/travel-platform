package com.travelplatform.service;

import org.springframework.stereotype.Component;

import java.security.SecureRandom;

/** Generates short, human-readable booking numbers such as {@code PRN-2HT6KM}. */
@Component
public class BookingNumberGenerator {

    // No I, O, 0 or 1: they are easy to confuse when read aloud or typed.
    private static final String ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    // 32^6 is about a billion numbers, so a collision stays very unlikely as bookings pile up.
    private static final int LENGTH = 6;

    private final SecureRandom random = new SecureRandom();

    public String next() {
        StringBuilder number = new StringBuilder("PRN-");
        for (int i = 0; i < LENGTH; i++) {
            number.append(ALPHABET.charAt(random.nextInt(ALPHABET.length())));
        }
        return number.toString();
    }
}
