package io.github.ydmq.broadenedae.core.primaryoutput;

import java.util.List;

import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.event.config.ModConfigEvent;

import io.github.ydmq.broadenedae.BroadenedAeMod;
import io.github.ydmq.broadenedae.core.terminalpin.TerminalPinScope;

public final class BroadenedAeConfig {
    public static final ForgeConfigSpec COMMON_SPEC;
    private static final ForgeConfigSpec.EnumValue<PrimaryOutputMode> PRIMARY_OUTPUT_MODE;
    private static final ForgeConfigSpec.BooleanValue ENABLE_AE2_ALL_PRIMARY;
    private static final ForgeConfigSpec.BooleanValue ENABLE_AE2_STABLE_CHANCE;
    private static final ForgeConfigSpec.BooleanValue ENABLE_UNIVERSAL_PATTERN;
    private static final ForgeConfigSpec.BooleanValue ENABLE_UNLIMITED_CRAFT_ORDERS;
    private static final ForgeConfigSpec.BooleanValue ENABLE_TERMINAL_PIN;
    private static final ForgeConfigSpec.EnumValue<TerminalPinScope> TERMINAL_PIN_SCOPE;
    private static final ForgeConfigSpec.ConfigValue<List<? extends String>> GTL_REFRESH_OPTIMIZATION_BLACKLIST;
    private static ModConfig activeCommonConfig;

    static {
        var builder = new ForgeConfigSpec.Builder();
        builder.comment("多主产物设置。").push("primaryOutputs");
        PRIMARY_OUTPUT_MODE = builder.comment("处理样板里哪些产物按主产物处理。")
                .defineEnum("mode", PrimaryOutputMode.ALL_OUTPUTS_PRIMARY);
        builder.pop();

        builder.comment(
                "Broadened AE：把多主产物、稳定概率、万能样板、长整数下单和终端置顶收进一个包。",
                "多主产物：处理样板可以认多个主产物。",
                "稳定概率配方：把概率配方按稳定结果来算。",
                "万能样板：一张样板顶一批同系配方。",
                "长整数下单：把 AE 下单输入上限抬到 long。",
                "终端置顶：在 ME 终端把物品置顶到列表最前。")
                .push("features");
        ENABLE_AE2_ALL_PRIMARY = builder.comment("启用多主产物。")
                .define("ae2allprimaryEnabled", true);
        ENABLE_AE2_STABLE_CHANCE = builder.comment("启用稳定概率配方。")
                .define("ae2stablechanceEnabled", true);
        ENABLE_UNIVERSAL_PATTERN = builder.comment("启用万能样板。")
                .define("universalPatternEnabled", true);
        ENABLE_UNLIMITED_CRAFT_ORDERS = builder.comment("把 AE 下单输入上限抬到 long。")
                .define("unlimitedCraftOrdersEnabled", true);
        ENABLE_TERMINAL_PIN = builder.comment("启用终端置顶。")
                .define("terminalPinEnabled", true);
        builder.pop();

        builder.comment("终端置顶设置。").push("terminalPin");
        TERMINAL_PIN_SCOPE = builder.comment("置顶列表保存范围：GLOBAL 全局一份，PER_WORLD 按存档/服务器分开。")
                .defineEnum("scope", TerminalPinScope.GLOBAL);
        builder.pop();

        builder.comment("GTL 刷新优化设置。").push("compatGtl");
        GTL_REFRESH_OPTIMIZATION_BLACKLIST = builder.comment(
                "命中的机器会跳过当前 GTL 刷新优化。")
                .defineListAllowEmpty("refreshOptimizationBlacklist", List.of(), entry -> entry instanceof String);
        builder.pop();

        COMMON_SPEC = builder.build();
    }

    private BroadenedAeConfig() {
    }

    public static PrimaryOutputMode mode() {
        return activeCommonConfig == null ? PrimaryOutputMode.ALL_OUTPUTS_PRIMARY : PRIMARY_OUTPUT_MODE.get();
    }

    public static void setMode(PrimaryOutputMode mode) {
        PRIMARY_OUTPUT_MODE.set(mode == null ? PrimaryOutputMode.ALL_OUTPUTS_PRIMARY : mode);
    }

    public static boolean ae2AllPrimaryEnabled() {
        return activeCommonConfig == null || ENABLE_AE2_ALL_PRIMARY.get();
    }

    public static void setAe2AllPrimaryEnabled(boolean enabled) {
        ENABLE_AE2_ALL_PRIMARY.set(enabled);
    }

    public static boolean ae2StableChanceEnabled() {
        return activeCommonConfig == null || ENABLE_AE2_STABLE_CHANCE.get();
    }

    public static void setAe2StableChanceEnabled(boolean enabled) {
        ENABLE_AE2_STABLE_CHANCE.set(enabled);
    }

    public static boolean universalPatternEnabled() {
        return activeCommonConfig == null || ENABLE_UNIVERSAL_PATTERN.get();
    }

    public static void setUniversalPatternEnabled(boolean enabled) {
        ENABLE_UNIVERSAL_PATTERN.set(enabled);
    }

    public static boolean unlimitedCraftOrdersEnabled() {
        return activeCommonConfig == null || ENABLE_UNLIMITED_CRAFT_ORDERS.get();
    }

    public static void setUnlimitedCraftOrdersEnabled(boolean enabled) {
        ENABLE_UNLIMITED_CRAFT_ORDERS.set(enabled);
    }

    public static boolean terminalPinEnabled() {
        return activeCommonConfig == null || ENABLE_TERMINAL_PIN.get();
    }

    public static void setTerminalPinEnabled(boolean enabled) {
        ENABLE_TERMINAL_PIN.set(enabled);
    }

    public static TerminalPinScope terminalPinScope() {
        return activeCommonConfig == null ? TerminalPinScope.GLOBAL : TERMINAL_PIN_SCOPE.get();
    }

    public static void setTerminalPinScope(TerminalPinScope scope) {
        TERMINAL_PIN_SCOPE.set(scope == null ? TerminalPinScope.GLOBAL : scope);
    }

    public static List<String> gtlRefreshOptimizationBlacklist() {
        if (activeCommonConfig == null) {
            return List.of();
        }

        return GTL_REFRESH_OPTIMIZATION_BLACKLIST.get().stream()
                .map(String::valueOf)
                .toList();
    }

    public static void save() {
        if (activeCommonConfig != null) {
            activeCommonConfig.save();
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
        if (config.getType() == ModConfig.Type.COMMON && BroadenedAeMod.MOD_ID.equals(config.getModId())) {
            activeCommonConfig = config;
        }
    }
}
