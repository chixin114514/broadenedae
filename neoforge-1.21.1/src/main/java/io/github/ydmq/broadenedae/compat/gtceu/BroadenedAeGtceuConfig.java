package io.github.ydmq.broadenedae.compat.gtceu;

import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.event.config.ModConfigEvent;

import io.github.ydmq.broadenedae.BroadenedAeMod;

public final class BroadenedAeGtceuConfig {
    public static final int STABLE_CIRCUIT_MAX = 32;
    public static final ModConfigSpec CLIENT_SPEC;
    private static final ModConfigSpec.IntValue PENALTY_MULTIPLIER;
    private static final ModConfigSpec.IntValue STABLE_CIRCUIT;
    private static ModConfig activeClientConfig;

    static {
        var builder = new ModConfigSpec.Builder();

        builder.comment("Stable recipe display settings.")
                .push("stableRecipes");

        PENALTY_MULTIPLIER = builder.comment("Batch multiplier used for stable chance recipes shown in JEI.")
                .defineInRange("penaltyMultiplier", 2, 1, 64);

        STABLE_CIRCUIT = builder.comment("Legacy value kept for old configs.")
                .defineInRange("stableCircuit", STABLE_CIRCUIT_MAX, 0, STABLE_CIRCUIT_MAX);

        builder.pop();
        CLIENT_SPEC = builder.build();
    }

    private BroadenedAeGtceuConfig() {
    }

    public static int penaltyMultiplier() {
        return Math.max(1, PENALTY_MULTIPLIER.get());
    }

    public static void setPenaltyMultiplier(int value) {
        PENALTY_MULTIPLIER.set(Math.max(1, Math.min(64, value)));
    }

    public static int stableCircuit() {
        return Math.max(0, Math.min(STABLE_CIRCUIT_MAX, STABLE_CIRCUIT.get()));
    }

    public static void setStableCircuit(int value) {
        STABLE_CIRCUIT.set(Math.max(0, Math.min(STABLE_CIRCUIT_MAX, value)));
    }

    public static void save() {
        if (activeClientConfig != null) {
            activeClientConfig.getLoadedConfig().save();
        }
    }

    @SubscribeEvent
    public static void onConfigLoading(ModConfigEvent.Loading event) {
        capture(event.getConfig());
    }

    @SubscribeEvent
    public static void onConfigReloading(ModConfigEvent.Reloading event) {
        capture(event.getConfig());
    }

    private static void capture(ModConfig config) {
        if (config.getType() == ModConfig.Type.CLIENT && BroadenedAeMod.MOD_ID.equals(config.getModId())) {
            activeClientConfig = config;
        }
    }
}
