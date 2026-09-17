package io.github.ydmq.broadenedae.client;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

public final class GuiColdStartProbe {
    private static volatile Session activeSession;

    private GuiColdStartProbe() {
    }

    public static void beginSession(String sessionId) {
        if (sessionId == null || sessionId.isBlank()) {
            throw new IllegalArgumentException("sessionId");
        }
        activeSession = new Session(sessionId, System.nanoTime());
    }

    public static Snapshot completeSession(String sessionId) {
        Session session = activeSession;
        if (session == null || !session.sessionId.equals(sessionId)) {
            return Snapshot.inactive(sessionId == null ? "" : sessionId);
        }

        Snapshot snapshot = session.snapshot(false);
        activeSession = null;
        return snapshot;
    }

    public static Snapshot currentSnapshot(String sessionId) {
        Session session = activeSession;
        if (session == null || !session.sessionId.equals(sessionId)) {
            return Snapshot.inactive(sessionId == null ? "" : sessionId);
        }
        return session.snapshot(true);
    }

    public static boolean isSessionActive(String sessionId) {
        Session session = activeSession;
        return session != null && session.sessionId.equals(sessionId);
    }

    public static long startSection() {
        return activeSession == null ? 0L : System.nanoTime();
    }

    public static void finishSection(String section, long startedAtNanos) {
        if (startedAtNanos == 0L) {
            return;
        }

        Session session = activeSession;
        if (session == null) {
            return;
        }

        long elapsed = System.nanoTime() - startedAtNanos;
        if (elapsed <= 0L) {
            return;
        }
        session.record(section, elapsed);
    }

    public record Snapshot(String sessionId, boolean active, long wallTimeNanos,
            Map<String, Long> sectionTotalsNanos, Map<String, Integer> sectionCalls) {
        private static Snapshot inactive(String sessionId) {
            return new Snapshot(sessionId, false, 0L, Map.of(), Map.of());
        }

        public long totalSectionNanos() {
            long total = 0L;
            for (long value : this.sectionTotalsNanos.values()) {
                total += value;
            }
            return total;
        }
    }

    private static final class Session {
        private final String sessionId;
        private final long startedAtNanos;
        private final Map<String, Long> sectionTotalsNanos = new LinkedHashMap<>();
        private final Map<String, Integer> sectionCalls = new LinkedHashMap<>();

        private Session(String sessionId, long startedAtNanos) {
            this.sessionId = sessionId;
            this.startedAtNanos = startedAtNanos;
        }

        private synchronized void record(String section, long elapsedNanos) {
            String key = section == null || section.isBlank() ? "<unnamed>" : section;
            this.sectionTotalsNanos.merge(key, elapsedNanos, Long::sum);
            this.sectionCalls.merge(key, 1, Integer::sum);
        }

        private synchronized Snapshot snapshot(boolean active) {
            return new Snapshot(
                    this.sessionId,
                    active,
                    Math.max(0L, System.nanoTime() - this.startedAtNanos),
                    Collections.unmodifiableMap(new LinkedHashMap<>(this.sectionTotalsNanos)),
                    Collections.unmodifiableMap(new LinkedHashMap<>(this.sectionCalls)));
        }
    }
}
