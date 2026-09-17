package io.github.ydmq.broadenedae.mixin.core;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(targets = "appeng.crafting.execution.ExecutingCraftingJob$TaskProgress", remap = false)
public interface ExecutingCraftingJobTaskProgressAccessor {
    @Accessor("value")
    long broadenedae$getValue();

    @Accessor("value")
    void broadenedae$setValue(long value);
}
