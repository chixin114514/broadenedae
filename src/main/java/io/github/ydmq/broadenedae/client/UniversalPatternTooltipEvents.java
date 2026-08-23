package io.github.ydmq.broadenedae.client;

import io.github.ydmq.broadenedae.BroadenedAeMod;
import io.github.ydmq.broadenedae.core.universalpattern.UniversalPatternSupport;
import io.github.ydmq.broadenedae.core.universalpattern.WildcardPatternPreviewHelper;
import net.minecraft.client.Minecraft;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.entity.player.ItemTooltipEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = BroadenedAeMod.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class UniversalPatternTooltipEvents {
    private UniversalPatternTooltipEvents() {
    }

    @SubscribeEvent
    public static void onItemTooltip(ItemTooltipEvent event) {
        long startedAtNanos = GuiColdStartProbe.startSection();
        try {
        var stack = event.getItemStack();
        if (!UniversalPatternSupport.isWildcardPattern(stack)) {
            return;
        }

        var tooltip = event.getToolTip();
        var level = event.getEntity() != null ? event.getEntity().level() : Minecraft.getInstance().level;

        WildcardPatternPreviewHelper.appendTooltip(stack, level, tooltip);
        } finally {
            GuiColdStartProbe.finishSection("item_tooltip.universal_pattern", startedAtNanos);
        }
    }
}
