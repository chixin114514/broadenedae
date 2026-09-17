package io.github.ydmq.broadenedae.core.universalpattern;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

final class PatternRequirementMatcher {
    private PatternRequirementMatcher() {
    }

    static Requirement requirement(List<String> optionKeys, long amount) {
        return new Requirement(List.copyOf(optionKeys), amount, false, false);
    }

    static Requirement patternOnlyRequirement(List<String> optionKeys, long amount) {
        return new Requirement(List.copyOf(optionKeys), amount, true, false);
    }

    static Requirement optionalRequirement(List<String> optionKeys, long amount) {
        return new Requirement(List.copyOf(optionKeys), amount, false, true);
    }

    static boolean matches(List<Requirement> requirements, Map<String, Long> remaining) {
        var ordered = new ArrayList<>(requirements);
        ordered.sort(java.util.Comparator
                .comparing(Requirement::optional)
                .thenComparingInt((Requirement requirement) -> requirement.optionKeys().size())
                .thenComparingLong(Requirement::amount));
        return matches(ordered, 0, remaining);
    }

    static boolean matchesSubset(List<Requirement> requirements, Map<String, Long> remaining) {
        var ordered = new ArrayList<>(requirements);
        ordered.sort(java.util.Comparator
                .comparing(Requirement::optional)
                .thenComparingInt((Requirement requirement) -> requirement.optionKeys().size())
                .thenComparingLong(Requirement::amount));
        return matchesSubset(ordered, 0, new java.util.LinkedHashMap<>(remaining));
    }

    static boolean matchesWithOptionalExtras(List<Requirement> requirements, Map<String, Long> base,
            Map<String, Long> extras) {
        var ordered = new ArrayList<>(requirements);
        ordered.sort(java.util.Comparator
                .comparing(Requirement::patternOnly).reversed()
                .thenComparing(Requirement::optional)
                .thenComparingInt((Requirement requirement) -> requirement.optionKeys().size())
                .thenComparingLong(Requirement::amount));
        var baseRemaining = new java.util.LinkedHashMap<>(base);
        var extraRemaining = new java.util.LinkedHashMap<>(extras);
        return matchesWithOptionalExtras(ordered, 0, baseRemaining, extraRemaining);
    }

    private static boolean matches(List<Requirement> requirements, int index, Map<String, Long> remaining) {
        if (index >= requirements.size()) {
            return remaining.values().stream().allMatch(amount -> amount == null || amount.longValue() == 0L);
        }

        var requirement = requirements.get(index);
        if (requirement.optional() && matches(requirements, index + 1, remaining)) {
            return true;
        }
        for (var optionKey : requirement.optionKeys()) {
            long available = remaining.getOrDefault(optionKey, 0L);
            if (available < requirement.amount()) {
                continue;
            }

            remaining.put(optionKey, available - requirement.amount());
            if (matches(requirements, index + 1, remaining)) {
                return true;
            }
            remaining.put(optionKey, available);
        }
        return false;
    }

    private static boolean matchesSubset(List<Requirement> requirements, int index, Map<String, Long> remaining) {
        if (remaining.values().stream().allMatch(amount -> amount == null || amount.longValue() == 0L)) {
            return true;
        }
        if (index >= requirements.size()) {
            return false;
        }

        var requirement = requirements.get(index);
        if (matchesSubset(requirements, index + 1, remaining)) {
            return true;
        }
        for (var optionKey : requirement.optionKeys()) {
            long available = remaining.getOrDefault(optionKey, 0L);
            if (available < requirement.amount()) {
                continue;
            }

            remaining.put(optionKey, available - requirement.amount());
            if (matchesSubset(requirements, index + 1, remaining)) {
                return true;
            }
            remaining.put(optionKey, available);
        }
        return false;
    }

    private static boolean matchesWithOptionalExtras(List<Requirement> requirements, int index,
            Map<String, Long> baseRemaining, Map<String, Long> extraRemaining) {
        if (index >= requirements.size()) {
            return baseRemaining.values().stream().allMatch(amount -> amount == null || amount.longValue() == 0L);
        }

        var requirement = requirements.get(index);
        if (requirement.optional() && matchesWithOptionalExtras(requirements, index + 1, baseRemaining, extraRemaining)) {
            return true;
        }
        for (var optionKey : requirement.optionKeys()) {
            long baseAvailable = baseRemaining.getOrDefault(optionKey, 0L);
            long extraAvailable = requirement.patternOnly() ? 0L : extraRemaining.getOrDefault(optionKey, 0L);
            if (baseAvailable + extraAvailable < requirement.amount()) {
                continue;
            }

            long baseUsed = Math.min(baseAvailable, requirement.amount());
            long extraUsed = requirement.amount() - baseUsed;
            baseRemaining.put(optionKey, baseAvailable - baseUsed);
            if (extraUsed > 0L) {
                extraRemaining.put(optionKey, extraAvailable - extraUsed);
            }

            if (matchesWithOptionalExtras(requirements, index + 1, baseRemaining, extraRemaining)) {
                return true;
            }

            baseRemaining.put(optionKey, baseAvailable);
            if (extraUsed > 0L) {
                extraRemaining.put(optionKey, extraAvailable);
            }
        }
        return false;
    }

    record Requirement(List<String> optionKeys, long amount, boolean patternOnly, boolean optional) {
    }
}
