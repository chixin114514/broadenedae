package io.github.ydmq.broadenedae.content;

import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTabs;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;

import io.github.ydmq.broadenedae.FeatureToggles;

public final class BroadenedAeContent {
    private BroadenedAeContent() {
    }

    public static void buildCreativeTabContents(BuildCreativeModeTabContentsEvent event) {
        if (!FeatureToggles.shouldRegisterUniversalPatternContent()) {
            return;
        }
        if (event.getTabKey() == CreativeModeTabs.SEARCH || event.getTabKey() == CreativeModeTabs.TOOLS_AND_UTILITIES) {
            event.accept(BroadenedAeItems.UNIVERSAL_PATTERN.get().getDefaultInstance(),
                    CreativeModeTab.TabVisibility.PARENT_AND_SEARCH_TABS);
            event.accept(BroadenedAeItems.UNIVERSAL_PATTERN_CRAFTING.get().getDefaultInstance(),
                    CreativeModeTab.TabVisibility.PARENT_AND_SEARCH_TABS);
        }
    }
}
