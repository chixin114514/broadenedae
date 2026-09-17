package io.github.ydmq.broadenedae.compat.eaep;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import appeng.menu.locator.MenuHostLocator;
import appeng.menu.me.items.PatternEncodingTermMenu;
import net.minecraft.server.level.ServerPlayer;

import io.github.ydmq.broadenedae.compat.gtceu.StablePatternContext;
import io.github.ydmq.broadenedae.compat.gtceu.StablePatternMetadata;

public final class PendingTerminalReopenContext {
    private static final long MAX_AGE_MILLIS = 10_000L;
    private static final Map<UUID, Entry> ENTRIES = new ConcurrentHashMap<>();

    private PendingTerminalReopenContext() {
    }

    public static void capture(ServerPlayer player, PatternEncodingTermMenu menu, String reason) {
        if (player == null || menu == null) {
            return;
        }

        pruneExpiredEntries();

        var locator = menu.getLocator();
        if (locator == null) {
            return;
        }

        StablePatternContext stableContext = null;
        if (menu instanceof StablePatternMenuHost stableMenu) {
            stableContext = stableMenu.broadenedae$getPendingStableContext();
            if (stableContext == null) {
                stableContext = StablePatternMetadata.readContext(stableMenu.broadenedae$getEncodedPatternStack());
            }
        }

        ENTRIES.put(player.getUUID(), new Entry(locator, menu.containerId, System.currentTimeMillis(), reason, stableContext));
    }

    public static StablePatternContext consumePendingContextForReopenedMenu(ServerPlayer player, int containerId,
            MenuHostLocator locator) {
        if (player == null || locator == null) {
            return null;
        }

        pruneExpiredEntries();

        var entry = ENTRIES.get(player.getUUID());
        if (entry == null) {
            return null;
        }

        if (!(player.containerMenu instanceof PatternEncodingTermMenu sourceMenu)
                || sourceMenu.containerId != entry.sourceContainerId()) {
            ENTRIES.remove(player.getUUID(), entry);
            return null;
        }

        if (entry.sourceContainerId() == containerId || !locator.equals(entry.locator())) {
            return null;
        }

        if (!ENTRIES.remove(player.getUUID(), entry)) {
            return null;
        }

        return entry.stableContext();
    }

    private static void pruneExpiredEntries() {
        long now = System.currentTimeMillis();
        ENTRIES.entrySet().removeIf(entry -> now - entry.getValue().createdAtMillis() > MAX_AGE_MILLIS);
    }

    public record Entry(MenuHostLocator locator, int sourceContainerId, long createdAtMillis, String reason,
            StablePatternContext stableContext) {
    }
}
