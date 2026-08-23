package io.github.ydmq.broadenedae.mixin.compat.gtl;

import org.spongepowered.asm.mixin.Mixin;

@Mixin(targets = "org.gtlcore.gtlcore.common.machine.multiblock.part.ae.MEPatternBufferRecipeHandlerTrait$MEFluidHandler",
        remap = false)
public abstract class GtlPatternBufferFluidInputHandlerMixin {
}
