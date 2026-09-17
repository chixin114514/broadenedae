package io.github.ydmq.broadenedae.core.universalpattern.reborn;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import appeng.api.crafting.IPatternDetails;
import io.github.ydmq.broadenedae.core.universalpattern.PatternIoFingerprintSupport;

public final class WildcardRecipeBlacklistSupport {
    private WildcardRecipeBlacklistSupport() {
    }

    public static List<String> normalize(List<String> recipeBlacklist) {
        if (recipeBlacklist == null || recipeBlacklist.isEmpty()) {
            return List.of();
        }

        var seen = new LinkedHashSet<String>();
        for (var entry : recipeBlacklist) {
            if (entry == null) {
                continue;
            }
            String fingerprint = entry.trim();
            if (!fingerprint.isEmpty()) {
                seen.add(fingerprint);
            }
        }
        return List.copyOf(seen);
    }

    @SafeVarargs
    public static List<String> merge(List<String>... recipeBlacklists) {
        var merged = new ArrayList<String>();
        if (recipeBlacklists == null || recipeBlacklists.length == 0) {
            return List.of();
        }
        for (var blacklist : recipeBlacklists) {
            merged.addAll(normalize(blacklist));
        }
        return normalize(merged);
    }

    public static Map<String, List<String>> normalizeBuckets(Map<String, List<String>> buckets) {
        if (buckets == null || buckets.isEmpty()) {
            return Map.of();
        }

        var normalized = new LinkedHashMap<String, List<String>>();
        for (var entry : buckets.entrySet()) {
            if (entry == null || entry.getKey() == null) {
                continue;
            }
            String bindingKey = entry.getKey().trim();
            if (bindingKey.isEmpty()) {
                continue;
            }
            var fingerprints = normalize(entry.getValue());
            if (!fingerprints.isEmpty()) {
                normalized.put(bindingKey, fingerprints);
            }
        }
        return Map.copyOf(normalized);
    }

    public static List<String> fingerprintsForBinding(Map<String, List<String>> buckets, String bindingKey) {
        if (bindingKey == null || bindingKey.isBlank() || buckets == null || buckets.isEmpty()) {
            return List.of();
        }
        return normalize(buckets.get(bindingKey));
    }

    public static boolean contains(Map<String, List<String>> buckets, String bindingKey, String fingerprint) {
        if (fingerprint == null || fingerprint.isBlank()) {
            return false;
        }
        return fingerprintsForBinding(buckets, bindingKey).contains(fingerprint);
    }

    public static boolean contains(Map<String, List<String>> buckets, String bindingKey, IPatternDetails details) {
        return containsAny(fingerprintsForBinding(buckets, bindingKey), details);
    }

    public static List<IPatternDetails> filter(List<IPatternDetails> patterns, List<String> recipeBlacklist) {
        if (patterns == null || patterns.isEmpty()) {
            return List.of();
        }

        var blacklist = normalize(recipeBlacklist);
        if (blacklist.isEmpty()) {
            return List.copyOf(patterns);
        }

        var filtered = new ArrayList<IPatternDetails>(patterns.size());
        Set<String> blacklistSet = new LinkedHashSet<>(blacklist);
        for (var details : patterns) {
            if (details == null) {
                continue;
            }
            if (!containsAny(blacklistSet, details)) {
                filtered.add(details);
            }
        }
        return List.copyOf(filtered);
    }

    public static String fingerprint(IPatternDetails details) {
        return details == null ? "null" : PatternIoFingerprintSupport.ioFingerprint(details);
    }

    public static List<String> fingerprintAliases(IPatternDetails details) {
        if (details == null) {
            return List.of("null");
        }

        String current = PatternIoFingerprintSupport.ioFingerprint(details);
        String legacy = PatternIoFingerprintSupport.legacyIoFingerprint(details);
        if (current.equals(legacy)) {
            return List.of(current);
        }
        return List.of(current, legacy);
    }

    public static boolean containsAny(List<String> recipeBlacklist, IPatternDetails details) {
        var blacklist = normalize(recipeBlacklist);
        if (blacklist.isEmpty()) {
            return false;
        }

        return containsAny(new LinkedHashSet<>(blacklist), details);
    }

    private static boolean containsAny(Set<String> blacklistSet, IPatternDetails details) {
        if (blacklistSet == null || blacklistSet.isEmpty()) {
            return false;
        }
        for (String fingerprint : fingerprintAliases(details)) {
            if (blacklistSet.contains(fingerprint)) {
                return true;
            }
        }
        return false;
    }
}
