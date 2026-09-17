package io.github.ydmq.broadenedae.content;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.MissingMappingsEvent;

import io.github.ydmq.broadenedae.BroadenedAeMod;
import io.github.ydmq.broadenedae.FeatureToggles;

public final class BroadenedAeContent {
    private static final String LEGACY_UNIVERSAL_PATTERN_NAMESPACE = "universal_pattern";
    private static final String LEGACY_WILDCARD_PATTERN_NAMESPACE = "wildcard_pattern_reborn";
    private static final String UNIVERSAL_PATTERN_NAME = "universal_pattern";
    private static final String LEGACY_WILDCARD_PATTERN_NAME = "wildcard_pattern";

    private BroadenedAeContent() {
    }

    public static void buildCreativeTabContents(BuildCreativeModeTabContentsEvent event) {
        if (!FeatureToggles.shouldRegisterUniversalPatternContent()) {
            return;
        }
        if (event.getTabKey() == CreativeModeTabs.SEARCH || event.getTabKey() == CreativeModeTabs.TOOLS_AND_UTILITIES) {
            event.accept(BroadenedAeItems.UNIVERSAL_PATTERN.get());
            event.accept(BroadenedAeItems.UNIVERSAL_PATTERN_CRAFTING.get());
        }
    }

    public static void onMissingItemMappings(MissingMappingsEvent event) {
        remapNamespace(event, LEGACY_UNIVERSAL_PATTERN_NAMESPACE);
        remapNamespace(event, LEGACY_WILDCARD_PATTERN_NAMESPACE);
    }

    private static void remapNamespace(MissingMappingsEvent event, String namespace) {
        for (var mapping : event.getMappings(ForgeRegistries.Keys.ITEMS, namespace)) {
            var key = mapping.getKey();
            String path = key.getPath();
            if (!UNIVERSAL_PATTERN_NAME.equals(path) && !LEGACY_WILDCARD_PATTERN_NAME.equals(path)) {
                continue;
            }
            mapping.remap(BroadenedAeItems.UNIVERSAL_PATTERN.get());
            BroadenedAeMod.LOGGER.info("Remapped legacy wildcard item id {} to {}.", key,
                    new ResourceLocation(BroadenedAeMod.MOD_ID, UNIVERSAL_PATTERN_NAME));
        }
    }
}
