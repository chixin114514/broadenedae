package io.github.ydmq.broadenedae.mixin.core;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import appeng.client.gui.me.common.MEStorageScreen;
import appeng.client.gui.style.ScreenStyle;
import appeng.menu.me.common.MEStorageMenu;
import io.github.ydmq.broadenedae.BroadenedAeMod;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

@Mixin(value = MEStorageScreen.class, remap = false)
public abstract class MEStorageScreenPerformanceMixin {
    private static final long BROADENEDAE_SLOW_TERMINAL_SCREEN_MILLIS = 50L;
    private static final int BROADENEDAE_PROFILED_FRAME_COUNT = 5;
    private static final int BROADENEDAE_PROFILED_UPDATE_TICKS = 5;

    @Unique
    private long broadenedae$screenInitStartedAtNanos;

    @Unique
    private long broadenedae$screenBgStartedAtNanos;

    @Unique
    private long broadenedae$screenFgStartedAtNanos;

    @Unique
    private int broadenedae$profiledDrawFrames;

    @Unique
    private long broadenedae$updateBeforeRenderStartedAtNanos;

    @Unique
    private long broadenedae$containerTickStartedAtNanos;

    @Unique
    private int broadenedae$profiledUpdateTicks;

    @Inject(method = "<init>", at = @At("TAIL"))
    private void broadenedae$logScreenConstruction(MEStorageMenu menu, Inventory inventory, Component title,
            ScreenStyle style,
            CallbackInfo ci) {
        BroadenedAeMod.LOGGER.debug("Constructed AE terminal screen class={} menu={}.",
                this.getClass().getName(),
                menu == null ? "<null>" : menu.getClass().getName());
    }

    @Inject(method = { "init", "m_7856_" }, at = @At("HEAD"))
    private void broadenedae$startScreenInitTimer(CallbackInfo ci) {
        this.broadenedae$screenInitStartedAtNanos = System.nanoTime();
    }

    @Inject(method = { "init", "m_7856_" }, at = @At("RETURN"))
    private void broadenedae$logSlowScreenInit(CallbackInfo ci) {
        long elapsedMillis = (System.nanoTime() - this.broadenedae$screenInitStartedAtNanos) / 1_000_000L;
        if (elapsedMillis >= BROADENEDAE_SLOW_TERMINAL_SCREEN_MILLIS) {
            BroadenedAeMod.LOGGER.debug("Slow AE terminal screen init took {} ms.", elapsedMillis);
        }
    }

    @Inject(method = "updateBeforeRender", at = @At("HEAD"))
    private void broadenedae$startUpdateBeforeRenderTimer(CallbackInfo ci) {
        if (this.broadenedae$profiledUpdateTicks < BROADENEDAE_PROFILED_UPDATE_TICKS) {
            this.broadenedae$updateBeforeRenderStartedAtNanos = System.nanoTime();
        }
    }

    @Inject(method = "updateBeforeRender", at = @At("RETURN"))
    private void broadenedae$logUpdateBeforeRender(CallbackInfo ci) {
        if (this.broadenedae$profiledUpdateTicks >= BROADENEDAE_PROFILED_UPDATE_TICKS) {
            return;
        }

        long elapsedMillis = (System.nanoTime() - this.broadenedae$updateBeforeRenderStartedAtNanos) / 1_000_000L;
        BroadenedAeMod.LOGGER.debug("AE terminal updateBeforeRender tick={} took {} ms on {}.",
                this.broadenedae$profiledUpdateTicks + 1,
                elapsedMillis,
                this.getClass().getName());
    }

    @Inject(method = "containerTick", at = @At("HEAD"))
    private void broadenedae$startContainerTickTimer(CallbackInfo ci) {
        if (this.broadenedae$profiledUpdateTicks < BROADENEDAE_PROFILED_UPDATE_TICKS) {
            this.broadenedae$containerTickStartedAtNanos = System.nanoTime();
        }
    }

    @Inject(method = "containerTick", at = @At("RETURN"))
    private void broadenedae$logContainerTick(CallbackInfo ci) {
        if (this.broadenedae$profiledUpdateTicks >= BROADENEDAE_PROFILED_UPDATE_TICKS) {
            return;
        }

        long elapsedMillis = (System.nanoTime() - this.broadenedae$containerTickStartedAtNanos) / 1_000_000L;
        BroadenedAeMod.LOGGER.debug("AE terminal containerTick tick={} took {} ms on {}.",
                this.broadenedae$profiledUpdateTicks + 1,
                elapsedMillis,
                this.getClass().getName());
        this.broadenedae$profiledUpdateTicks++;
    }

    @Inject(method = "drawBG", at = @At("HEAD"))
    private void broadenedae$startScreenBgTimer(GuiGraphics guiGraphics, int offsetX, int offsetY, int mouseX, int mouseY,
            float partialTicks, CallbackInfo ci) {
        if (this.broadenedae$profiledDrawFrames < BROADENEDAE_PROFILED_FRAME_COUNT) {
            this.broadenedae$screenBgStartedAtNanos = System.nanoTime();
        }
    }

    @Inject(method = "drawBG", at = @At("RETURN"))
    private void broadenedae$logSlowScreenBg(GuiGraphics guiGraphics, int offsetX, int offsetY, int mouseX, int mouseY,
            float partialTicks, CallbackInfo ci) {
        if (this.broadenedae$profiledDrawFrames >= BROADENEDAE_PROFILED_FRAME_COUNT) {
            return;
        }

        long elapsedMillis = (System.nanoTime() - this.broadenedae$screenBgStartedAtNanos) / 1_000_000L;
        if (elapsedMillis >= BROADENEDAE_SLOW_TERMINAL_SCREEN_MILLIS) {
            BroadenedAeMod.LOGGER.debug("Slow AE terminal drawBG frame={} took {} ms.",
                    this.broadenedae$profiledDrawFrames + 1, elapsedMillis);
        }
    }

    @Inject(method = "drawFG", at = @At("HEAD"))
    private void broadenedae$startScreenFgTimer(GuiGraphics guiGraphics, int offsetX, int offsetY, int mouseX, int mouseY,
            CallbackInfo ci) {
        if (this.broadenedae$profiledDrawFrames < BROADENEDAE_PROFILED_FRAME_COUNT) {
            this.broadenedae$screenFgStartedAtNanos = System.nanoTime();
        }
    }

    @Inject(method = "drawFG", at = @At("RETURN"))
    private void broadenedae$logSlowScreenFg(GuiGraphics guiGraphics, int offsetX, int offsetY, int mouseX, int mouseY,
            CallbackInfo ci) {
        if (this.broadenedae$profiledDrawFrames >= BROADENEDAE_PROFILED_FRAME_COUNT) {
            return;
        }

        long elapsedMillis = (System.nanoTime() - this.broadenedae$screenFgStartedAtNanos) / 1_000_000L;
        if (elapsedMillis >= BROADENEDAE_SLOW_TERMINAL_SCREEN_MILLIS) {
            BroadenedAeMod.LOGGER.debug("Slow AE terminal drawFG frame={} took {} ms.",
                    this.broadenedae$profiledDrawFrames + 1, elapsedMillis);
        }
        this.broadenedae$profiledDrawFrames++;
    }
}
