package io.github.ydmq.broadenedae.core.universalpattern;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import com.gregtechceu.gtceu.common.item.behavior.IntCircuitBehaviour;

import appeng.api.crafting.IPatternDetails;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.GenericStack;
import appeng.api.stacks.KeyCounter;
import net.minecraft.world.level.Level;

public class UniversalSlottedPatternDetails implements IPatternDetails {
    private final IPatternDetails delegate;
    private final int slotIndex;
    private final String variantKey;
    private final boolean hideIntegratedCircuitsFromInputs;
    private boolean allowScaling;
    private int multiplierLimit;

    public UniversalSlottedPatternDetails(IPatternDetails delegate, int slotIndex) {
        this(delegate, slotIndex, null);
    }

    public UniversalSlottedPatternDetails(IPatternDetails delegate, int slotIndex, String variantKey) {
        this(delegate, slotIndex, variantKey, false);
    }

    public UniversalSlottedPatternDetails(IPatternDetails delegate, int slotIndex, String variantKey,
            boolean hideIntegratedCircuitsFromInputs) {
        this.delegate = Objects.requireNonNull(delegate, "delegate");
        if (slotIndex < 0) {
            throw new IllegalArgumentException("Invalid slot index: " + slotIndex);
        }
        this.slotIndex = slotIndex;
        this.variantKey = variantKey;
        this.hideIntegratedCircuitsFromInputs = hideIntegratedCircuitsFromInputs;
    }

    public static UniversalSlottedPatternDetails of(IPatternDetails delegate, int slotIndex, String variantKey,
            boolean hideIntegratedCircuitsFromInputs) {
        if (delegate instanceof appeng.blockentity.crafting.IMolecularAssemblerSupportedPattern assemblerDelegate) {
            return new UniversalAssemblerSlottedPatternDetails(assemblerDelegate, slotIndex, variantKey,
                    hideIntegratedCircuitsFromInputs);
        }
        return new UniversalSlottedPatternDetails(delegate, slotIndex, variantKey, hideIntegratedCircuitsFromInputs);
    }

    public IPatternDetails delegate() {
        return this.delegate;
    }

    public int slotIndex() {
        return this.slotIndex;
    }

    public String variantKey() {
        return this.variantKey;
    }

    public boolean hideIntegratedCircuitsFromInputs() {
        return this.hideIntegratedCircuitsFromInputs;
    }

    @Override
    public AEItemKey getDefinition() {
        return delegate.getDefinition();
    }

    @Override
    public IInput[] getInputs() {
        var originalInputs = this.delegate.getInputs();
        if (!this.hideIntegratedCircuitsFromInputs || originalInputs.length == 0) {
            return originalInputs;
        }

        var filteredInputs = new ArrayList<IInput>(originalInputs.length);
        for (var input : originalInputs) {
            if (input == null) {
                continue;
            }
            var filtered = broadenedae$filterIntegratedCircuit(input);
            if (filtered != null) {
                filteredInputs.add(filtered);
            }
        }
        return filteredInputs.toArray(IInput[]::new);
    }

    @Override
    public GenericStack getPrimaryOutput() {
        return delegate.getPrimaryOutput();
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

    private static IInput broadenedae$filterIntegratedCircuit(IInput input) {
        var possibleInputs = input.getPossibleInputs();
        if (possibleInputs.length == 0) {
            return input;
        }

        var filtered = new ArrayList<GenericStack>(possibleInputs.length);
        for (var possibleInput : possibleInputs) {
            if (possibleInput == null) {
                continue;
            }
            if (possibleInput.what() instanceof AEItemKey itemKey
                    && IntCircuitBehaviour.isIntegratedCircuit(itemKey.toStack(1))) {
                continue;
            }
            filtered.add(possibleInput);
        }
        if (filtered.isEmpty()) {
            return null;
        }
        if (filtered.size() == possibleInputs.length) {
            return input;
        }

        long multiplier = input.getMultiplier();
        return new IInput() {
            @Override
            public GenericStack[] getPossibleInputs() {
                return filtered.toArray(GenericStack[]::new);
            }

            @Override
            public long getMultiplier() {
                return multiplier;
            }

            @Override
            public AEKey getRemainingKey(AEKey template) {
                return input.getRemainingKey(template);
            }

            @Override
            public boolean isValid(AEKey key, Level level) {
                return input.isValid(key, level);
            }
        };
    }

    public boolean eap$allowScaling() {
        return this.allowScaling;
    }

    public void eap$setAllowScaling(boolean allowScaling) {
        this.allowScaling = allowScaling;
    }

    public int eap$getMultiplierLimit() {
        return this.multiplierLimit;
    }

    public void eap$setMultiplierLimit(int multiplierLimit) {
        this.multiplierLimit = multiplierLimit;
    }

    @Override
    public boolean equals(Object obj) {
        if (this == obj) {
            return true;
        }
        if (!(obj instanceof UniversalSlottedPatternDetails other)) {
            return false;
        }
        return this.slotIndex == other.slotIndex
                && this.hideIntegratedCircuitsFromInputs == other.hideIntegratedCircuitsFromInputs
                && Objects.equals(this.variantKey, other.variantKey)
                && this.delegate.equals(other.delegate);
    }

    @Override
    public int hashCode() {
        return Objects.hash(this.delegate, this.slotIndex, this.variantKey, this.hideIntegratedCircuitsFromInputs);
    }

    @Override
    public String toString() {
        return "UniversalSlottedPatternDetails[delegate=" + this.delegate + ", slotIndex=" + this.slotIndex
                + ", variantKey=" + this.variantKey + ", hideIntegratedCircuitsFromInputs="
                + this.hideIntegratedCircuitsFromInputs + "]";
    }
}
