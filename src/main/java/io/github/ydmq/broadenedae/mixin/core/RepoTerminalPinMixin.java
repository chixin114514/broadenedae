package io.github.ydmq.broadenedae.mixin.core;

import java.util.ArrayList;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import appeng.client.gui.me.common.Repo;
import appeng.menu.me.common.GridInventoryEntry;
import io.github.ydmq.broadenedae.FeatureToggles;
import io.github.ydmq.broadenedae.client.TerminalPinManager;

@Mixin(value = Repo.class, remap = false)
public abstract class RepoTerminalPinMixin {
    @Shadow
    @Final
    private ArrayList<GridInventoryEntry> view;

    @Shadow
    public abstract boolean isPaused();

    @Inject(method = "updateView", at = @At("RETURN"))
    private void broadenedae$hoistPinnedEntries(CallbackInfo ci) {
        if (this.isPaused() || !FeatureToggles.isTerminalPinEnabled()) {
            return;
        }
        TerminalPinManager.hoist(this.view);
    }
}
