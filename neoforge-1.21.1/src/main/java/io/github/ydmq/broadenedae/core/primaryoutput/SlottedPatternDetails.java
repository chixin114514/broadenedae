package io.github.ydmq.broadenedae.core.primaryoutput;

import java.util.List;
import java.util.Objects;

import appeng.api.crafting.IPatternDetails;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.GenericStack;
import appeng.api.stacks.KeyCounter;

public record SlottedPatternDetails(IPatternDetails delegate, int slotIndex, int primaryOutputIndex)
        implements IPatternDetails {
    public SlottedPatternDetails {
        Objects.requireNonNull(delegate, "delegate");
        if (slotIndex < 0) {
            throw new IllegalArgumentException("Invalid slot index: " + slotIndex);
        }
        if (primaryOutputIndex < 0 || primaryOutputIndex >= delegate.getOutputs().size()) {
            throw new IllegalArgumentException("Invalid primary output index: " + primaryOutputIndex);
        }
    }

    @Override
    public AEItemKey getDefinition() {
        return delegate.getDefinition();
    }

    @Override
    public IInput[] getInputs() {
        return delegate.getInputs();
    }

    @Override
    public GenericStack getPrimaryOutput() {
        return delegate.getOutputs().get(primaryOutputIndex);
    }

    @Override
    public List<GenericStack> getOutputs() {
        return delegate.getOutputs();
    }

    @Override
    public boolean supportsPushInputsToExternalInventory() {
        return delegate.supportsPushInputsToExternalInventory();
    }

    @Override
    public void pushInputsToExternalInventory(KeyCounter[] inputHolder, PatternInputSink inputSink) {
        delegate.pushInputsToExternalInventory(inputHolder, inputSink);
    }
}
