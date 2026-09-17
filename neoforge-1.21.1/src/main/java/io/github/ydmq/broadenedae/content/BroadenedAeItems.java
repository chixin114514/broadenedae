package io.github.ydmq.broadenedae.content;

import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

import com.gregtechceu.gtceu.api.item.ComponentItem;

import io.github.ydmq.broadenedae.BroadenedAeMod;
import io.github.ydmq.broadenedae.core.universalpattern.reborn.WildcardPatternBehavior;
import io.github.ydmq.broadenedae.core.universalpattern.reborn.WildcardPatternMode;

import net.minecraft.world.item.Item;

public final class BroadenedAeItems {
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(BroadenedAeMod.MOD_ID);
    public static final DeferredItem<ComponentItem> UNIVERSAL_PATTERN = ITEMS.register("universal_pattern", () -> {
        ComponentItem item = new ComponentItem(new Item.Properties().stacksTo(1));
        item.attachComponents(new WildcardPatternBehavior(WildcardPatternMode.PROCESSING));
        return item;
    });
    public static final DeferredItem<ComponentItem> UNIVERSAL_PATTERN_CRAFTING = ITEMS.register("universal_pattern_crafting", () -> {
        ComponentItem item = new ComponentItem(new Item.Properties().stacksTo(1));
        item.attachComponents(new WildcardPatternBehavior(WildcardPatternMode.CRAFTING));
        return item;
    });

    static {
        // Item ids used by the historical mods this mod absorbed. Declared as registry aliases
        // because NeoForge 1.21 has no MissingMappingsEvent equivalent. Aliases must be added
        // before the RegisterEvent fires, which holds because this class is loaded from the mod
        // constructor while the DeferredRegister is being handed to the mod bus.
        var target = ResourceLocation.fromNamespaceAndPath(BroadenedAeMod.MOD_ID, "universal_pattern");
        ITEMS.addAlias(ResourceLocation.fromNamespaceAndPath("universal_pattern", "universal_pattern"), target);
        ITEMS.addAlias(ResourceLocation.fromNamespaceAndPath("universal_pattern", "wildcard_pattern"), target);
        ITEMS.addAlias(ResourceLocation.fromNamespaceAndPath("wildcard_pattern_reborn", "universal_pattern"), target);
        ITEMS.addAlias(ResourceLocation.fromNamespaceAndPath("wildcard_pattern_reborn", "wildcard_pattern"), target);
    }

    private BroadenedAeItems() {
    }
}
