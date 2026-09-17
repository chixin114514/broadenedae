package io.github.ydmq.broadenedae.core.universalpattern;

import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.GenericStack;
import appeng.api.stacks.KeyCounter;
import appeng.blockentity.crafting.IMolecularAssemblerSupportedPattern;
import java.util.List;
import java.util.Objects;
import net.minecraft.core.NonNullList;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.level.Level;

public final class UniversalAssemblerPatternDetails implements IMolecularAssemblerSupportedPattern {
    private final IMolecularAssemblerSupportedPattern delegate;
    private final AEItemKey definition;

    public UniversalAssemblerPatternDetails(IMolecularAssemblerSupportedPattern delegate, ItemStack definitionStack) {
        this.delegate = Objects.requireNonNull(delegate, "delegate");
        this.definition = Objects.requireNonNull(AEItemKey.of(definitionStack), "definition");
    }

    public IMolecularAssemblerSupportedPattern delegate() {
        return this.delegate;
    }

    public AEItemKey delegateDefinition() {
        return this.delegate.getDefinition();
    }

    @Override
    public AEItemKey getDefinition() {
        return this.definition;
    }

    @Override
    public IInput[] getInputs() {
        return this.delegate.getInputs();
    }

    @Override
    public GenericStack getPrimaryOutput() {
        return this.delegate.getPrimaryOutput();
    }

    @Override
    public List<GenericStack> getOutputs() {
        return this.delegate.getOutputs();
    }

    @Override
    public boolean supportsPushInputsToExternalInventory() {
        return this.delegate.supportsPushInputsToExternalInventory();
    }

    @Override
    public void pushInputsToExternalInventory(KeyCounter[] inputHolder, PatternInputSink inputSink) {
        this.delegate.pushInputsToExternalInventory(inputHolder, inputSink);
    }

    @Override
    public ItemStack assemble(CraftingInput container, Level level) {
        return this.delegate.assemble(container, level);
    }

    @Override
    public boolean isItemValid(int slot, AEItemKey key, Level level) {
        return this.delegate.isItemValid(slot, key, level);
    }

    @Override
    public boolean isSlotEnabled(int slot) {
        return this.delegate.isSlotEnabled(slot);
    }

    @Override
    public void fillCraftingGrid(KeyCounter[] inputHolder, CraftingGridAccessor craftingGrid) {
        this.delegate.fillCraftingGrid(inputHolder, craftingGrid);
    }

    @Override
    public NonNullList<ItemStack> getRemainingItems(CraftingInput container) {
        return this.delegate.getRemainingItems(container);
    }
}
