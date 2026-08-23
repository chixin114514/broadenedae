package io.github.ydmq.broadenedae.core.universalpattern;

import org.jetbrains.annotations.Nullable;

import appeng.api.crafting.IPatternDetails;
import appeng.api.crafting.IPatternDetailsDecoder;
import appeng.api.stacks.AEItemKey;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

public final class UniversalPatternDecoder implements IPatternDetailsDecoder {
    public static final UniversalPatternDecoder INSTANCE = new UniversalPatternDecoder();

    private UniversalPatternDecoder() {
    }

    @Override
    public boolean isEncodedPattern(ItemStack stack) {
        return UniversalPatternSupport.isWildcardPattern(stack);
    }

    @Nullable
    @Override
    public IPatternDetails decodePattern(AEItemKey what, Level level) {
        if (level == null) {
            return null;
        }

        return decodePattern(what.toStack(), level, false);
    }

    @Nullable
    @Override
    public IPatternDetails decodePattern(ItemStack what, Level level, boolean tryRecovery) {
        if (level == null || !UniversalPatternSupport.isWildcardPattern(what)) {
            return null;
        }

        return UniversalPatternSupport.decodeFirstPattern(what, level, UniversalPatternSupport.shouldKeepByProduct(false));
    }
}
