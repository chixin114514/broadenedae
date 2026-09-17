package io.github.ydmq.broadenedae.compat.gtl;

import java.util.List;
import java.util.Locale;

import appeng.api.inventories.InternalInventory;
import io.github.ydmq.broadenedae.core.primaryoutput.BroadenedAeConfig;

public final class GtlPatternBufferRefreshScopeSupport {
    private GtlPatternBufferRefreshScopeSupport() {
    }

    public static boolean isTerminalPatternSlot(InternalInventory terminalInventory, int slot) {
        if (terminalInventory == null || slot < 0) {
            return false;
        }
        return slot < terminalInventory.size();
    }

    public static boolean shouldRequestPerSlotRefresh(InternalInventory terminalInventory, int slot,
            boolean bulkRefreshing) {
        return !bulkRefreshing && isTerminalPatternSlot(terminalInventory, slot);
    }

    public static boolean shouldScheduleNodeRecoveryRefresh(boolean pendingRecoveryRefresh, boolean nodeActive) {
        return pendingRecoveryRefresh && nodeActive;
    }

    public static boolean isRefreshOptimizationBlacklisted(String machineFingerprint) {
        return isRefreshOptimizationBlacklisted(machineFingerprint, BroadenedAeConfig.gtlRefreshOptimizationBlacklist());
    }

    public static boolean isRefreshOptimizationBlacklisted(String machineFingerprint, List<String> blacklistEntries) {
        if (machineFingerprint == null || machineFingerprint.isBlank() || blacklistEntries == null
                || blacklistEntries.isEmpty()) {
            return false;
        }

        String normalizedFingerprint = machineFingerprint.toLowerCase(Locale.ROOT);
        for (var entry : blacklistEntries) {
            if (entry == null) {
                continue;
            }

            String normalizedEntry = entry.trim().toLowerCase(Locale.ROOT);
            if (!normalizedEntry.isBlank() && normalizedFingerprint.contains(normalizedEntry)) {
                return true;
            }
        }
        return false;
    }

    public static boolean shouldRequestPerSlotRefresh(InternalInventory terminalInventory, int slot,
            boolean bulkRefreshing, boolean refreshOptimizationBlacklisted) {
        return refreshOptimizationBlacklisted || shouldRequestPerSlotRefresh(terminalInventory, slot, bulkRefreshing);
    }

    public static boolean shouldScheduleNodeRecoveryRefresh(boolean pendingRecoveryRefresh, boolean nodeActive,
            boolean refreshOptimizationBlacklisted) {
        return nodeActive && (refreshOptimizationBlacklisted || pendingRecoveryRefresh);
    }

    public static List<Integer> deferredRefreshDelays(boolean refreshOptimizationBlacklisted) {
        return refreshOptimizationBlacklisted ? List.of(1, 20, 60) : List.of(1);
    }
}
