package io.github.ydmq.broadenedae.client;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

import appeng.api.stacks.AEKey;
import appeng.menu.me.common.GridInventoryEntry;
import net.minecraft.client.Minecraft;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.NbtIo;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.fml.loading.FMLPaths;

import io.github.ydmq.broadenedae.BroadenedAeMod;
import io.github.ydmq.broadenedae.core.primaryoutput.BroadenedAeConfig;
import io.github.ydmq.broadenedae.core.terminalpin.TerminalPinScope;
import io.github.ydmq.broadenedae.core.terminalpin.TerminalPinState;

/**
 * Client-side owner of the terminal pin list: context-keyed persistence plus the view hoist used
 * by the Repo mixin. Never touches AE2's own {@code PinnedKeys}.
 */
public final class TerminalPinManager {
    private static TerminalPinState cached;
    private static String cachedKey;

    private TerminalPinManager() {
    }

    public static synchronized TerminalPinState state() {
        var key = contextKey();
        if (cached == null || !key.equals(cachedKey)) {
            var registries = registryAccess();
            if (registries == null) {
                return new TerminalPinState();
            }

            cached = loadFrom(fileFor(key), registries);
            cachedKey = key;
        }
        return cached;
    }

    public static synchronized void toggle(AEKey what) {
        var registries = registryAccess();
        if (registries == null) {
            return;
        }

        var state = state();
        state.toggle(what);
        var file = fileFor(cachedKey);
        try {
            Files.createDirectories(file.getParent());
            NbtIo.write(state.save(registries), file);
        } catch (IOException exception) {
            BroadenedAeMod.LOGGER.warn("Failed to save terminal pins to {}", file, exception);
        }
    }

    public static synchronized void hoist(List<GridInventoryEntry> view) {
        var state = state();
        if (state.isEmpty() || view.isEmpty()) {
            return;
        }
        var pinned = new ArrayList<GridInventoryEntry>();
        var rest = new ArrayList<GridInventoryEntry>(view.size());
        for (var entry : view) {
            var what = entry.getWhat();
            if (what != null && state.isPinned(what)) {
                pinned.add(entry);
            } else {
                rest.add(entry);
            }
        }
        if (pinned.isEmpty()) {
            return;
        }
        pinned.sort(Comparator.comparingInt(entry -> state.indexOf(entry.getWhat())));
        view.clear();
        view.addAll(pinned);
        view.addAll(rest);
    }

    private static TerminalPinState loadFrom(Path file, HolderLookup.Provider registries) {
        if (!Files.isRegularFile(file)) {
            return new TerminalPinState();
        }
        try {
            return TerminalPinState.load(NbtIo.read(file), registries);
        } catch (Exception exception) {
            BroadenedAeMod.LOGGER.warn("Failed to read terminal pins from {}", file, exception);
            return new TerminalPinState();
        }
    }

    private static HolderLookup.Provider registryAccess() {
        var minecraft = Minecraft.getInstance();
        var level = minecraft.level;
        if (level != null) {
            return level.registryAccess();
        }
        var connection = minecraft.getConnection();
        return connection == null ? null : connection.registryAccess();
    }

    private static String contextKey() {
        if (BroadenedAeConfig.terminalPinScope() == TerminalPinScope.GLOBAL) {
            return "global";
        }
        var minecraft = Minecraft.getInstance();
        var singleplayerServer = minecraft.getSingleplayerServer();
        if (singleplayerServer != null) {
            var worldFolder = singleplayerServer.getWorldPath(LevelResource.ROOT)
                    .toAbsolutePath().normalize().getFileName().toString();
            return sanitize("sp-" + worldFolder);
        }
        var serverData = minecraft.getCurrentServer();
        if (serverData != null && serverData.ip != null && !serverData.ip.isBlank()) {
            return sanitize("mp-" + serverData.ip);
        }
        return "global";
    }

    private static String sanitize(String raw) {
        return raw.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9._-]", "_");
    }

    private static Path fileFor(String key) {
        return FMLPaths.CONFIGDIR.get().resolve("broadenedae").resolve("terminal-pins-" + key + ".dat");
    }
}
