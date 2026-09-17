package io.github.ydmq.broadenedae.core.universalpattern;

import java.util.List;
import java.util.Objects;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;

import appeng.api.crafting.IPatternDetails;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.GenericStack;
import appeng.api.stacks.KeyCounter;
import net.minecraft.world.item.ItemStack;

public final class UniversalPatternDetails implements IPatternDetails {
    private final IPatternDetails delegate;
    private final AEItemKey definition;
    private boolean allowScaling;
    private int multiplierLimit;
    private boolean scalingStateSet;

    public UniversalPatternDetails(IPatternDetails delegate, ItemStack definitionStack) {
        this.delegate = Objects.requireNonNull(delegate, "delegate");
        this.definition = Objects.requireNonNull(AEItemKey.of(definitionStack), "definition");
    }

    public IPatternDetails delegate() {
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

    public boolean eap$allowScaling() {
        if (this.scalingStateSet) {
            return this.allowScaling;
        }
        Object result = invokeOptional(this.delegate, "eap$allowScaling");
        return result instanceof Boolean bool ? bool : false;
    }

    public void eap$setAllowScaling(boolean allowScaling) {
        this.allowScaling = allowScaling;
        this.scalingStateSet = true;
        invokeOptional(this.delegate, "eap$setAllowScaling", boolean.class, allowScaling);
    }

    public int eap$getMultiplierLimit() {
        if (this.scalingStateSet) {
            return this.multiplierLimit;
        }
        Object result = invokeOptional(this.delegate, "eap$getMultiplierLimit");
        return result instanceof Number number ? number.intValue() : 0;
    }

    public void eap$setMultiplierLimit(int multiplierLimit) {
        this.multiplierLimit = multiplierLimit;
        this.scalingStateSet = true;
        invokeOptional(this.delegate, "eap$setMultiplierLimit", int.class, multiplierLimit);
    }

    private static Object invokeOptional(Object target, String methodName, Class<?> parameterType, Object argument) {
        Method method = findMethod(target.getClass(), methodName, parameterType);
        if (method == null) {
            return null;
        }
        try {
            return method.invoke(target, argument);
        } catch (IllegalAccessException | InvocationTargetException exception) {
            throw new RuntimeException("Failed to invoke optional smart-doubling method " + methodName, exception);
        }
    }

    private static Object invokeOptional(Object target, String methodName) {
        Method method = findMethod(target.getClass(), methodName);
        if (method == null) {
            return null;
        }
        try {
            return method.invoke(target);
        } catch (IllegalAccessException | InvocationTargetException exception) {
            throw new RuntimeException("Failed to invoke optional smart-doubling method " + methodName, exception);
        }
    }

    private static Method findMethod(Class<?> type, String methodName, Class<?>... parameterTypes) {
        Class<?> current = type;
        while (current != null) {
            try {
                Method method = current.getDeclaredMethod(methodName, parameterTypes);
                method.setAccessible(true);
                return method;
            } catch (NoSuchMethodException ignored) {
                current = current.getSuperclass();
            }
        }
        return null;
    }
}
