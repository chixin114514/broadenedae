package io.github.ydmq.broadenedae.client;

import java.util.ArrayList;

import appeng.client.gui.AEBaseScreen;
import appeng.menu.me.items.PatternEncodingTermMenu;
import appeng.menu.slot.FakeSlot;
import appeng.parts.encoding.EncodingMode;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import io.github.ydmq.broadenedae.BroadenedAeMod;
import io.github.ydmq.broadenedae.core.primaryoutput.ProcessingPrimaryOutputMenu;

@Mod.EventBusSubscriber(modid = BroadenedAeMod.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class ProcessingPrimaryToggleOverlay {
    private static final int TOGGLE_SIZE = 5;
    private static final int TOGGLE_AREA_X_OFFSET = -16;
    private static final int TOGGLE_AREA_Y_OFFSET = 0;
    private static final int TOGGLE_AREA_WIDTH = 8;
    private static final int TOGGLE_AREA_HEIGHT = 16;
    private static final int TOGGLE_INSET_X = 2;
    private static final int TOGGLE_INSET_Y = 5;

    private ProcessingPrimaryToggleOverlay() {
    }

    @SubscribeEvent
    public static void onRender(ScreenEvent.Render.Post event) {
        var context = resolveContext(event.getScreen());
        if (context == null) {
            return;
        }

        GuiGraphics guiGraphics = event.getGuiGraphics();
        for (int slotIndex = 0; slotIndex < context.outputs.length; slotIndex++) {
            var slot = context.outputs[slotIndex];
            if (!broadenedae$isVisibleOutputSlot(slot)) {
                continue;
            }

            boolean selected = slotIndex == context.fixedPrimarySlot
                    || context.menuAccess.broadenedae$isProcessingOutputPrimary(slotIndex);
            renderToggle(guiGraphics,
                    context.screen.getGuiLeft() + slot.x + TOGGLE_AREA_X_OFFSET,
                    context.screen.getGuiTop() + slot.y + TOGGLE_AREA_Y_OFFSET,
                    selected,
                    slotIndex == context.fixedPrimarySlot,
                    context.multiPrimary);
        }

        int hovered = findHoveredSlot(context, event.getMouseX(), event.getMouseY());
        if (hovered < 0) {
            return;
        }

        var tooltip = new ArrayList<Component>();
        tooltip.add(hovered == context.fixedPrimarySlot
                ? Component.literal("第一个产物固定为主产物")
                : (context.menuAccess.broadenedae$isProcessingOutputPrimary(hovered)
                        ? Component.literal("已勾选，视为主产物")
                        : Component.literal("未勾选，视为副产物")));
        if (context.multiPrimary) {
            tooltip.add(Component.literal("当前样板为多主产物样式"));
        }
        guiGraphics.renderTooltip(Minecraft.getInstance().font, tooltip, java.util.Optional.empty(), event.getMouseX(),
                event.getMouseY());
    }

    @SubscribeEvent
    public static void onMouseClick(ScreenEvent.MouseButtonPressed.Pre event) {
        if (event.getButton() != 0) {
            return;
        }

        var context = resolveContext(event.getScreen());
        if (context == null) {
            return;
        }

        int hovered = findHoveredSlot(context, event.getMouseX(), event.getMouseY());
        if (hovered < 0) {
            return;
        }

        if (hovered != context.fixedPrimarySlot) {
            context.menuAccess.broadenedae$toggleProcessingOutputPrimary(hovered);
        }
        event.setCanceled(true);
    }

    private static Context resolveContext(Object screenObject) {
        if (!(screenObject instanceof AEBaseScreen<?> baseScreen)
                || !(screenObject instanceof AbstractContainerScreen<?> containerScreen)) {
            return null;
        }

        var rawMenu = containerScreen.getMenu();
        if (!(rawMenu instanceof PatternEncodingTermMenu menu)
                || !(rawMenu instanceof ProcessingPrimaryOutputMenu menuAccess)
                || !menuAccess.broadenedae$isSelectableMode()
                || menu.getMode() != EncodingMode.PROCESSING) {
            return null;
        }

        var outputs = menu.getProcessingOutputSlots();
        int fixedPrimarySlot = getFixedPrimarySlot(outputs);
        if (fixedPrimarySlot < 0) {
            return null;
        }

        boolean multiPrimary = countSelectedPrimaryOutputs(menuAccess, outputs, fixedPrimarySlot) > 1;
        return new Context(baseScreen, menuAccess, outputs, fixedPrimarySlot, multiPrimary);
    }

    private static int findHoveredSlot(Context context, double mouseX, double mouseY) {
        for (int slotIndex = 0; slotIndex < context.outputs.length; slotIndex++) {
            var slot = context.outputs[slotIndex];
            if (!broadenedae$isVisibleOutputSlot(slot)) {
                continue;
            }

            int x = context.screen.getGuiLeft() + slot.x + TOGGLE_AREA_X_OFFSET;
            int y = context.screen.getGuiTop() + slot.y + TOGGLE_AREA_Y_OFFSET;
            if (isWithin(mouseX, mouseY, x, y, TOGGLE_AREA_WIDTH, TOGGLE_AREA_HEIGHT)) {
                return slotIndex;
            }
        }
        return -1;
    }

    private static void renderToggle(GuiGraphics guiGraphics, int areaX, int areaY, boolean selected, boolean locked,
            boolean multiPrimary) {
        var pose = guiGraphics.pose();
        pose.pushPose();
        pose.translate(0.0F, 0.0F, 200.0F);

        int areaBorder = locked ? 0xFFE8F4FF : (multiPrimary ? 0xFFFFD66B : 0xFF8FA5B8);
        int areaFill = locked ? 0xCC305A7A : (multiPrimary ? 0xCC6E4C12 : 0xAA263746);
        guiGraphics.fill(areaX, areaY, areaX + TOGGLE_AREA_WIDTH, areaY + TOGGLE_AREA_HEIGHT, areaBorder);
        guiGraphics.fill(areaX + 1, areaY + 1, areaX + TOGGLE_AREA_WIDTH - 1, areaY + TOGGLE_AREA_HEIGHT - 1,
                areaFill);

        if (multiPrimary && !locked) {
            guiGraphics.fill(areaX + TOGGLE_AREA_WIDTH - 2, areaY + 1, areaX + TOGGLE_AREA_WIDTH - 1,
                    areaY + TOGGLE_AREA_HEIGHT - 1, 0xFFFFD66B);
        }

        int x = areaX + TOGGLE_INSET_X;
        int y = areaY + TOGGLE_INSET_Y;
        int border = locked ? 0xFFFFFFFF : (selected ? 0xFFF0F7FF : (multiPrimary ? 0xFFFFE3A3 : 0xFF98A8B6));
        int fill = selected ? (locked ? 0xFF5FA7DB : (multiPrimary ? 0xFFC68C1A : 0xFF3EAF62))
                : (multiPrimary ? 0x66543814 : 0x33404F5C);
        guiGraphics.fill(x, y, x + TOGGLE_SIZE, y + TOGGLE_SIZE, border);
        guiGraphics.fill(x + 1, y + 1, x + TOGGLE_SIZE - 1, y + TOGGLE_SIZE - 1, fill);

        if (selected) {
            int check = 0xFFFFFFFF;
            guiGraphics.fill(x + 1, y + 2, x + 2, y + 4, check);
            guiGraphics.fill(x + 2, y + 3, x + 3, y + 5, check);
            guiGraphics.fill(x + 3, y + 2, x + 4, y + 4, check);
        }

        pose.popPose();
    }

    private static int getFixedPrimarySlot(FakeSlot[] outputs) {
        for (int i = 0; i < outputs.length; i++) {
            if (!outputs[i].getItem().isEmpty()) {
                return i;
            }
        }
        return -1;
    }

    private static int countSelectedPrimaryOutputs(ProcessingPrimaryOutputMenu menuAccess, FakeSlot[] outputs,
            int fixedPrimarySlot) {
        int count = 0;
        for (int slotIndex = 0; slotIndex < outputs.length; slotIndex++) {
            if (!broadenedae$isVisibleOutputSlot(outputs[slotIndex])) {
                continue;
            }
            if (slotIndex == fixedPrimarySlot || menuAccess.broadenedae$isProcessingOutputPrimary(slotIndex)) {
                count++;
            }
        }
        return count;
    }

    private static boolean broadenedae$isVisibleOutputSlot(FakeSlot slot) {
        return slot != null && slot.isActive() && !slot.getItem().isEmpty();
    }

    private static boolean isWithin(double mouseX, double mouseY, int x, int y, int width, int height) {
        return mouseX >= x && mouseX < x + width && mouseY >= y && mouseY < y + height;
    }

    private record Context(AEBaseScreen<?> screen, ProcessingPrimaryOutputMenu menuAccess, FakeSlot[] outputs,
            int fixedPrimarySlot, boolean multiPrimary) {
    }
}
