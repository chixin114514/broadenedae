package io.github.ydmq.broadenedae.client;

import appeng.client.gui.me.common.MEStorageScreen;
import appeng.client.gui.me.common.Repo;
import appeng.client.gui.me.common.RepoSlot;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.client.settings.KeyConflictContext;
import net.minecraftforge.client.settings.KeyModifier;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.lwjgl.glfw.GLFW;

import io.github.ydmq.broadenedae.BroadenedAeMod;
import io.github.ydmq.broadenedae.FeatureToggles;

@Mod.EventBusSubscriber(modid = BroadenedAeMod.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class TerminalPinScreenEvents {
    private static final int PIN_OUTLINE = 0xFF3A0A08;
    private static final int PIN_HEAD = 0xFFE8382A;
    private static final int PIN_HIGHLIGHT = 0xFFFFC9C2;
    private static final int PIN_NEEDLE = 0xFFE6E6E6;

    private TerminalPinScreenEvents() {
    }

    @SubscribeEvent
    public static void onScreenKeyPressed(ScreenEvent.KeyPressed.Pre event) {
        if (!FeatureToggles.isTerminalPinEnabled()) {
            return;
        }
        if (!(event.getScreen() instanceof MEStorageScreen<?> screen)) {
            return;
        }
        if (screen.getFocused() instanceof EditBox
                && affectsTextInput(event.getKeyCode(), event.getScanCode())) {
            return; // 搜索框输入中只让位给会打字/编辑文本的键；Alt 这类非输入键照常置顶
        }
        var mapping = TerminalPinKeyMappings.PIN_TERMINAL_ITEM;
        if (mapping.isUnbound()) {
            return;
        }
        var pressed = InputConstants.getKey(event.getKeyCode(), event.getScanCode());
        if (!pressed.equals(mapping.getKey())) {
            return; // 直接比对绑定键；不能用 isActiveAndMatches（KeyModifier.NONE 在按住 Alt 时不激活，默认 Alt 永远匹配不上）
        }
        if (mapping.getKeyModifier() != KeyModifier.NONE
                && !mapping.getKeyModifier().isActive(KeyConflictContext.GUI)) {
            return; // 用户配了组合修饰键（如 CTRL+P）时要求修饰键按下
        }
        if (!(screen.getSlotUnderMouse() instanceof RepoSlot repoSlot)) {
            return;
        }
        var entry = repoSlot.getEntry();
        var what = entry == null ? null : entry.getWhat();
        if (what == null) {
            return;
        }
        TerminalPinManager.toggle(what);
        if (screen.getMenu().getClientRepo() instanceof Repo repo) {
            repo.updateView();
        }
        event.setCanceled(true);
    }

    private static boolean affectsTextInput(int keyCode, int scanCode) {
        if (GLFW.glfwGetKeyName(keyCode, scanCode) != null) {
            return true; // 可打印字符键：用户把置顶键改成字母/数字等时，聚焦输入框优先打字
        }
        return switch (keyCode) {
            case GLFW.GLFW_KEY_SPACE, GLFW.GLFW_KEY_BACKSPACE, GLFW.GLFW_KEY_DELETE,
                    GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER, GLFW.GLFW_KEY_TAB,
                    GLFW.GLFW_KEY_LEFT, GLFW.GLFW_KEY_RIGHT, GLFW.GLFW_KEY_UP, GLFW.GLFW_KEY_DOWN,
                    GLFW.GLFW_KEY_HOME, GLFW.GLFW_KEY_END, GLFW.GLFW_KEY_INSERT,
                    GLFW.GLFW_KEY_PAGE_UP, GLFW.GLFW_KEY_PAGE_DOWN, GLFW.GLFW_KEY_ESCAPE -> true;
            default -> false;
        };
    }

    @SubscribeEvent
    public static void onScreenRender(ScreenEvent.Render.Post event) {
        if (!FeatureToggles.isTerminalPinEnabled()) {
            return;
        }
        if (!(event.getScreen() instanceof MEStorageScreen<?> screen)) {
            return;
        }
        var state = TerminalPinManager.state();
        if (state.isEmpty()) {
            return;
        }
        var guiGraphics = event.getGuiGraphics();
        for (var slot : screen.getMenu().slots) {
            if (!(slot instanceof RepoSlot repoSlot) || !repoSlot.isActive()) {
                continue;
            }
            var entry = repoSlot.getEntry();
            var what = entry == null ? null : entry.getWhat();
            if (what == null || !state.isPinned(what)) {
                continue;
            }
            renderPinBadge(guiGraphics, screen.getGuiLeft() + repoSlot.x, screen.getGuiTop() + repoSlot.y);
        }
    }

    private static void renderPinBadge(GuiGraphics guiGraphics, int slotX, int slotY) {
        int x = slotX - 1;
        int y = slotY - 1;
        var pose = guiGraphics.pose();
        pose.pushPose();
        pose.translate(0.0F, 0.0F, 300.0F); // 盖过物品图标与数量文本（≤200），仍在悬浮提示（400）之下
        // 圆头图钉：深色描边圆角钉帽 + 亮红帽面 + 左上高光 + 下垂钉针
        guiGraphics.fill(x + 1, y, x + 4, y + 5, PIN_OUTLINE);
        guiGraphics.fill(x, y + 1, x + 5, y + 4, PIN_OUTLINE);
        guiGraphics.fill(x + 1, y + 1, x + 4, y + 4, PIN_HEAD);
        guiGraphics.fill(x + 1, y + 1, x + 2, y + 2, PIN_HIGHLIGHT);
        guiGraphics.fill(x + 1, y + 5, x + 4, y + 6, PIN_OUTLINE);
        guiGraphics.fill(x + 2, y + 5, x + 3, y + 7, PIN_NEEDLE);
        pose.popPose();
    }
}
