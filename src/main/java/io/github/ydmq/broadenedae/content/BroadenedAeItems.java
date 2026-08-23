package io.github.ydmq.broadenedae.content;

import com.gregtechceu.gtceu.api.item.ComponentItem;
import io.github.ydmq.broadenedae.BroadenedAeMod;
import io.github.ydmq.broadenedae.core.universalpattern.reborn.WildcardPatternBehavior;
import io.github.ydmq.broadenedae.core.universalpattern.reborn.WildcardPatternMode;
import net.minecraft.world.item.Item;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public final class BroadenedAeItems {
    public static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, BroadenedAeMod.MOD_ID);
    public static final RegistryObject<ComponentItem> UNIVERSAL_PATTERN = ITEMS.register("universal_pattern", () -> {
        ComponentItem item = ComponentItem.create(new Item.Properties().stacksTo(1));
        item.attachComponents(new WildcardPatternBehavior(WildcardPatternMode.PROCESSING));
        return item;
    });
    public static final RegistryObject<ComponentItem> UNIVERSAL_PATTERN_CRAFTING = ITEMS.register("universal_pattern_crafting", () -> {
        ComponentItem item = ComponentItem.create(new Item.Properties().stacksTo(1));
        item.attachComponents(new WildcardPatternBehavior(WildcardPatternMode.CRAFTING));
        return item;
    });

    private BroadenedAeItems() {
    }
}
