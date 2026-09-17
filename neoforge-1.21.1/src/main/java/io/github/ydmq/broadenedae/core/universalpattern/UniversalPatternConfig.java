package io.github.ydmq.broadenedae.core.universalpattern;

import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.event.config.ModConfigEvent;
import io.github.ydmq.broadenedae.BroadenedAeMod;

public final class UniversalPatternConfig {
    public static final ModConfigSpec CLIENT_SPEC;
    private static final ModConfigSpec.BooleanValue ENABLE_WHEEL_AMOUNT_ADJUST;
    private static ModConfig activeClientConfig;

    static {
        var builder = new ModConfigSpec.Builder();

        builder.comment("Editor settings.")
                .push("editor");

        ENABLE_WHEEL_AMOUNT_ADJUST = builder.comment("Allow mouse wheel amount changes in the editor.")
                .define("enableWheelAmountAdjust", false);

        builder.pop();
        CLIENT_SPEC = builder.build();
    }

    private UniversalPatternConfig() {
    }

    public static boolean wheelAmountAdjustEnabled() {
        return ENABLE_WHEEL_AMOUNT_ADJUST.get();
    }

    public static void setWheelAmountAdjustEnabled(boolean value) {
        ENABLE_WHEEL_AMOUNT_ADJUST.set(value);
    }

    public static float wheelAmountAdjustDuration() {
        return wheelAmountAdjustEnabled() ? 1.0f : 0.0f;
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
