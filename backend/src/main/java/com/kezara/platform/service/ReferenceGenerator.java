package com.kezara.platform.service;

import org.springframework.stereotype.Component;

import java.security.SecureRandom;
import java.time.Year;
import java.time.ZoneOffset;
import java.util.function.Predicate;

/** Customer-facing references such as QT-2026-K7M4XQ (no 0/O/1/I so they are easy to read over the phone). */
@Component
public class ReferenceGenerator {

    private static final String ALPHABET = "23456789ABCDEFGHJKLMNPQRSTUVWXYZ";
    private final SecureRandom random = new SecureRandom();

    public String next(String prefix, Predicate<String> exists) {
        for (int attempt = 0; attempt < 10; attempt++) {
            StringBuilder sb = new StringBuilder(prefix).append('-')
                    .append(Year.now(ZoneOffset.UTC).getValue()).append('-');
            for (int i = 0; i < 6; i++) {
                sb.append(ALPHABET.charAt(random.nextInt(ALPHABET.length())));
            }
            String ref = sb.toString();
            if (!exists.test(ref)) return ref;
        }
        throw new IllegalStateException("Could not generate a unique reference");
    }
}
