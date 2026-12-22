package com.paddy.ropeescape.leaderboard;

import java.security.SecureRandom;

final class Username {
    private static final String GENERATED_PREFIX = "RopePlayer";

    private Username() {}

    static String generate(SecureRandom random) {
        return GENERATED_PREFIX + (10000 + random.nextInt(90000));
    }

    static boolean isGenerated(String name) {
        if (name == null || !name.startsWith(GENERATED_PREFIX)
                || name.length() != GENERATED_PREFIX.length() + 5) return false;
        for (int i = GENERATED_PREFIX.length(); i < name.length(); i++) {
            char digit = name.charAt(i);
            if (digit < '0' || digit > '9') return false;
        }
        return true;
    }

    static String normalize(String input) {
        return input == null ? "" : input.trim();
    }

    static boolean isEmpty(String name) {
        return normalize(name).isEmpty();
    }
}
