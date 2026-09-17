package io.github.ydmq.broadenedae.mixin.core;

import java.util.Map;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import appeng.api.crafting.IPatternDetails;
import appeng.api.stacks.KeyCounter;
import appeng.crafting.inv.CraftingSimulationState;

@Mixin(value = CraftingSimulationState.class, remap = false)
public interface CraftingSimulationStateAccessor {
    @Accessor("crafts")
    Map<IPatternDetails, Long> broadenedae$getCrafts();

    @Accessor("bytes")
    double broadenedae$getBytes();

    @Accessor("requiredExtract")
    KeyCounter broadenedae$getRequiredExtract();

    @Accessor("emittedItems")
    KeyCounter broadenedae$getEmittedItems();
}
