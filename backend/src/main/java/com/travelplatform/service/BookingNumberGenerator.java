package com.travelplatform.service;

import org.springframework.stereotype.Component;

import java.security.SecureRandom;

/** Generates short, human-readable booking numbers such as {@code PRN-2HT6}. */
@Component
public class BookingNumberGenerator {

    // No I, O, 0 or 1: they are easy to confuse when read aloud or typed.
    private static final String ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final int LENGTH = 4;

    private final SecureRandom random = new SecureRandom();

    public String next() {
        StringBuilder number = new StringBuilder("PRN-");
        for (int i = 0; i < LENGTH; i++) {
            number.append(ALPHABET.charAt(random.nextInt(ALPHABET.length())));
        }
        return number.toString();
    }
}
