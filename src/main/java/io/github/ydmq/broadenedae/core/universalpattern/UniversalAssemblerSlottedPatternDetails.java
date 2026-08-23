package io.github.ydmq.broadenedae.core.universalpattern;

import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.KeyCounter;
import appeng.blockentity.crafting.IMolecularAssemblerSupportedPattern;
import net.minecraft.core.NonNullList;
import net.minecraft.world.Container;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

public final class UniversalAssemblerSlottedPatternDetails extends UniversalSlottedPatternDetails
        implements IMolecularAssemblerSupportedPattern {
    public UniversalAssemblerSlottedPatternDetails(IMolecularAssemblerSupportedPattern delegate, int slotIndex,
            String variantKey, boolean hideIntegratedCircuitsFromInputs) {
        super(delegate, slotIndex, variantKey, hideIntegratedCircuitsFromInputs);
    }

    private IMolecularAssemblerSupportedPattern assemblerDelegate() {
        return (IMolecularAssemblerSupportedPattern) delegate();
    }

    @Override
    public ItemStack assemble(Container container, Level level) {
        return assemblerDelegate().assemble(container, level);
    }

    @Override
    public boolean isItemValid(int slot, AEItemKey key, Level level) {
        return assemblerDelegate().isItemValid(slot, key, level);
    }

    @Override
    public boolean isSlotEnabled(int slot) {
        return assemblerDelegate().isSlotEnabled(slot);
    }

    @Override
    public void fillCraftingGrid(KeyCounter[] inputHolder, CraftingGridAccessor craftingGrid) {
        assemblerDelegate().fillCraftingGrid(inputHolder, craftingGrid);
    }

    @Override
    public NonNullList<ItemStack> getRemainingItems(CraftingContainer container) {
        return assemblerDelegate().getRemainingItems(container);
    }
}
