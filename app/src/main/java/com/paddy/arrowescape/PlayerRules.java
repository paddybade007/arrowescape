package com.paddy.arrowescape;

import java.util.HashSet;
import java.util.Set;
import java.util.regex.Pattern;

final class PlayerRules {
    private static final Pattern USERNAME = Pattern.compile("[A-Za-z0-9][A-Za-z0-9_ ]*");
    private static final Pattern COMPLETION = Pattern.compile(
            "(stars|daily|(?:best|rating)\\.(?:CLASSIC|DAILY|ZEN|TIME|ENDLESS))\\.([0-9]+)");
    private PlayerRules() {}

    static String nameError(String name) {
        if (name.length() < 3 || name.length() > 20) return "Use 3 to 20 characters.";
        if (!name.equals(name.trim()) || !USERNAME.matcher(name).matches()) {
            return "Start with a letter or number. Use only English letters, numbers, underscores, or spaces.";
        }
        return null;
    }

    static int uniqueClears(String snapshot) {
        return uniqueClears(snapshot, 0, 0);
    }

    static int uniqueClears(String snapshot, int restoredThrough, int restoredExtras) {
        Set<String> cleared = clears(snapshot, restoredThrough);
        int extras = (int) cleared.stream().filter(key -> !key.startsWith("campaign:")).count();
        return restoredThrough + cleared.size() - Math.min(extras, restoredExtras);
    }

    static int nonCampaignClears(String snapshot) {
        return clears(snapshot, Integer.MAX_VALUE).size();
    }

    private static Set<String> clears(String snapshot, int restoredThrough) {
        Set<String> cleared = new HashSet<>();
        for (String entry : snapshot.split("\n")) {
            int separator = entry.indexOf('=');
            if (separator < 1) continue;
            var match = COMPLETION.matcher(entry.substring(0, separator));
            if (!match.matches()) continue;
            try {
                int id = Integer.parseInt(match.group(2));
                if (id <= 0 || Integer.parseInt(entry.substring(separator + 1)) <= 0) continue;
                String mode = match.group(1);
                String type = mode.equals("daily") || mode.endsWith(".DAILY") ? "daily:"
                        : mode.endsWith(".ENDLESS") ? "endless:" : "campaign:";
                if (!type.equals("campaign:") || id > restoredThrough) cleared.add(type + id);
            } catch (NumberFormatException ignored) {
                // Leave unreadable records out of the count.
            }
        }
        return cleared;
    }
}
