package io.github.ydmq.broadenedae.compat.gtl;

import java.util.Arrays;

import appeng.api.crafting.IPatternDetails;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.GenericStack;
import appeng.api.stacks.KeyCounter;

public final class StableResolvedPatternDetails implements IPatternDetails {
    private final IPatternDetails delegate;
    private final int slotIndex;
    private final GenericStack[] outputs;
    private final int primaryOutputIndex;

    public StableResolvedPatternDetails(IPatternDetails delegate, int slotIndex, GenericStack[] outputs) {
        this.delegate = delegate;
        this.slotIndex = slotIndex;
        this.outputs = outputs == null ? new GenericStack[0] : outputs.clone();
        this.primaryOutputIndex = broadenedae$resolvePrimaryOutputIndex(delegate);
    }

    public IPatternDetails delegate() {
        return this.delegate;
    }

    public int slotIndex() {
        return this.slotIndex;
    }

    @Override
    public AEItemKey getDefinition() {
        return this.delegate.getDefinition();
    }

    @Override
    public IInput[] getInputs() {
        return this.delegate.getInputs();
    }

    @Override
    public GenericStack getPrimaryOutput() {
        if (this.outputs.length == 0) {
            return null;
        }
        int index = Math.max(0, Math.min(this.primaryOutputIndex, this.outputs.length - 1));
        return this.outputs[index];
    }

    @Override
    public GenericStack[] getOutputs() {
        return this.outputs.clone();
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
    public int hashCode() {
        int result = this.delegate.hashCode();
        result = 31 * result + this.slotIndex;
        result = 31 * result + this.primaryOutputIndex;
        result = 31 * result + Arrays.hashCode(this.outputs);
        return result;
    }

    @Override
    public boolean equals(Object obj) {
        if (this == obj) {
            return true;
        }
        if (!(obj instanceof StableResolvedPatternDetails other)) {
            return false;
        }
        return this.slotIndex == other.slotIndex
                && this.primaryOutputIndex == other.primaryOutputIndex
                && this.delegate.equals(other.delegate)
                && Arrays.equals(this.outputs, other.outputs);
    }

    private static int broadenedae$resolvePrimaryOutputIndex(IPatternDetails delegate) {
        if (delegate == null) {
            return 0;
        }

        var delegateOutputs = delegate.getOutputs();
        if (delegateOutputs == null || delegateOutputs.length == 0) {
            return 0;
        }

        var primaryOutput = delegate.getPrimaryOutput();
        if (primaryOutput == null) {
            return 0;
        }

        for (int index = 0; index < delegateOutputs.length; index++) {
            if (primaryOutput.equals(delegateOutputs[index])) {
                return index;
            }
        }

        return 0;
    }
}
