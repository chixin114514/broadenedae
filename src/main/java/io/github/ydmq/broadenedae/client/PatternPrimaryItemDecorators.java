package io.github.ydmq.broadenedae.client;

import appeng.core.definitions.AEItems;
import appeng.crafting.pattern.EncodedPatternItem;
import io.github.ydmq.broadenedae.BroadenedAeMod;
import io.github.ydmq.broadenedae.content.BroadenedAeItems;
import io.github.ydmq.broadenedae.core.primaryoutput.PatternPrimaryOutputs;
import io.github.ydmq.broadenedae.core.universalpattern.UniversalPatternSupport;
import io.github.ydmq.broadenedae.core.universalpattern.WildcardPatternPreviewHelper;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterItemDecorationsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = BroadenedAeMod.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class PatternPrimaryItemDecorators {
    private PatternPrimaryItemDecorators() {
    }

    @SubscribeEvent
    public static void onRegisterItemDecorations(RegisterItemDecorationsEvent event) {
        for (var item : BuiltInRegistries.ITEM) {
            if (item == Items.AIR) {
                continue;
            }
            event.register(item,
                    (guiGraphics, font, stack, xOffset, yOffset) -> renderDecorations(guiGraphics, stack,
                            xOffset, yOffset));
        }
    }

    public static void renderMultiPrimaryBadgeAt(net.minecraft.client.gui.GuiGraphics guiGraphics, int xOffset,
            int yOffset, float zOffset) {
        guiGraphics.pose().pushPose();
        guiGraphics.pose().translate(0.0F, 0.0F, zOffset);
        int left = xOffset + 9;
        int top = yOffset + 1;
        guiGraphics.fill(left, top, left + 7, top + 3, 0xFF5B3700);
        guiGraphics.fill(left + 1, top + 1, left + 6, top + 2, 0xFFFFE18B);
        guiGraphics.fill(left + 1, top + 2, left + 6, top + 3, 0xFFFFD66B);
        guiGraphics.fill(left + 4, top + 3, left + 7, top + 7, 0xFF5B3700);
        guiGraphics.fill(left + 5, top + 4, left + 6, top + 6, 0xFFFFE18B);
        guiGraphics.fill(left + 4, top + 4, left + 5, top + 6, 0xFFFFD66B);
        guiGraphics.pose().popPose();
    }

    private static boolean renderDecorations(net.minecraft.client.gui.GuiGraphics guiGraphics, ItemStack stack,
            int xOffset, int yOffset) {
        long startedAtNanos = GuiColdStartProbe.startSection();
        try {
            renderUniversalPatternPreview(guiGraphics, stack, xOffset, yOffset);
            renderMultiPrimaryBadge(guiGraphics, stack, xOffset, yOffset);
            return false;
        } finally {
            GuiColdStartProbe.finishSection("item_decorations.total", startedAtNanos);
        }
    }

    private static void renderUniversalPatternPreview(net.minecraft.client.gui.GuiGraphics guiGraphics, ItemStack stack,
            int xOffset, int yOffset) {
        long startedAtNanos = GuiColdStartProbe.startSection();
        try {
        if (stack.getItem() != BroadenedAeItems.UNIVERSAL_PATTERN.get()
                && stack.getItem() != BroadenedAeItems.UNIVERSAL_PATTERN_CRAFTING.get()) {
            return;
        }

        var level = Minecraft.getInstance().level;
        var preview = WildcardPatternPreviewHelper.getDisplayStack(stack, level);
        ItemStack renderStack;
        if (preview.isEmpty() || UniversalPatternSupport.isWildcardPattern(preview)) {
            renderStack = AEItems.PROCESSING_PATTERN.stack();
        } else {
            renderStack = preview;
        }

        if (renderStack.isEmpty()) {
            return;
        }

        guiGraphics.pose().pushPose();
        guiGraphics.pose().translate(xOffset, yOffset, 0.0F);
        guiGraphics.renderItem(renderStack, 0, 0);
        guiGraphics.pose().popPose();
        } finally {
            GuiColdStartProbe.finishSection("item_decorations.universal_preview", startedAtNanos);
        }
    }

    private static void renderMultiPrimaryBadge(net.minecraft.client.gui.GuiGraphics guiGraphics, ItemStack stack,
            int xOffset, int yOffset) {
        long startedAtNanos = GuiColdStartProbe.startSection();
        try {
        if (!PatternPrimaryOutputs.hasBadgeMetadata(stack) && !(stack.getItem() instanceof EncodedPatternItem)) {
            return;
        }
        if (!PatternPrimaryOutputs.shouldRenderMultiPrimaryBadge(stack, Minecraft.getInstance().level)) {
            return;
        }

        renderMultiPrimaryBadgeAt(guiGraphics, xOffset, yOffset, 220.0F);
        } finally {
            GuiColdStartProbe.finishSection("item_decorations.primary_badge", startedAtNanos);
        }
    }
}
