package io.github.ydmq.broadenedae.core.universalpattern;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;

import appeng.api.crafting.IPatternDetails;
import appeng.crafting.pattern.AEProcessingPattern;
import io.github.ydmq.broadenedae.BroadenedAeMod;
import io.github.ydmq.broadenedae.core.primaryoutput.StableResolvedPatternDetails;
import io.github.ydmq.broadenedae.core.primaryoutput.SlottedPatternDetails;
import io.github.ydmq.broadenedae.core.primaryoutput.WrappedPatternDetails;

public final class UniversalPatternScalingSupport {
    private static final Class<?> SCALED_PATTERN_CLASS = broadenedae$universalpattern$loadClass(
            "com.extendedae_plus.api.crafting.ScaledProcessingPattern");
    private static final Class<?> AWARE_PATTERN_CLASS = broadenedae$universalpattern$loadClass(
            "com.extendedae_plus.api.smartDoubling.ISmartDoublingAwarePattern");
    private static final Class<?> HOLDER_PATTERN_CLASS = broadenedae$universalpattern$loadClass(
            "com.extendedae_plus.api.smartDoubling.ISmartDoublingHolder");
    // EAEP 1.4.x/1.5.x on NeoForge used ISmartDoubling; 1.6.x replaced it with ISmartDoublingHolder.
    private static final Class<?> OLD_SMART_DOUBLING_CLASS = broadenedae$universalpattern$loadClass(
            "com.extendedae_plus.api.smartDoubling.ISmartDoubling");
    private static final Class<?> PATTERN_SCALER_CLASS = broadenedae$universalpattern$loadClass(
            "com.extendedae_plus.util.smartDoubling.PatternScaler");

    private static final Method SCALED_GET_ORIGINAL = broadenedae$universalpattern$findMethod(SCALED_PATTERN_CLASS,
            "getOriginal");
    // EAEP 1.6.2 no longer exposes getMultiplier(); the multiplier is the protected final field.
    private static final Field SCALED_MULTIPLIER_FIELD = broadenedae$universalpattern$findField(SCALED_PATTERN_CLASS,
            "multiplier");

    private static final Method AWARE_ALLOW_SCALING = broadenedae$universalpattern$findMethod(AWARE_PATTERN_CLASS,
            "eap$allowScaling");
    private static final Method AWARE_SET_ALLOW_SCALING = broadenedae$universalpattern$findMethod(AWARE_PATTERN_CLASS,
            "eap$setAllowScaling", boolean.class);
    private static final Method AWARE_GET_MULTIPLIER_LIMIT = broadenedae$universalpattern$findMethod(AWARE_PATTERN_CLASS,
            "eap$getMultiplierLimit");
    private static final Method AWARE_SET_MULTIPLIER_LIMIT = broadenedae$universalpattern$findMethod(AWARE_PATTERN_CLASS,
            "eap$setMultiplierLimit", int.class);

    private static final Method HOLDER_GET_PROVIDER_LIMIT = broadenedae$universalpattern$findMethod(HOLDER_PATTERN_CLASS,
            "eap$getProviderSmartDoublingLimit");
    private static final Method OLD_SMART_DOUBLING_GET = broadenedae$universalpattern$findMethodQuiet(
            OLD_SMART_DOUBLING_CLASS, "eap$getSmartDoubling");
    private static final Method PATTERN_SCALER_CREATE_SCALED = broadenedae$universalpattern$findMethod(
            PATTERN_SCALER_CLASS, "createScaled", IPatternDetails.class, long.class);
    private static final Method PATTERN_SCALER_GET_COMPUTED_MUL = broadenedae$universalpattern$findMethodQuiet(
            PATTERN_SCALER_CLASS, "getComputedMul", IPatternDetails.class, int.class);
    // NeoForge EAEP before 1.6.0 still used the AEProcessingPattern overload.
    private static final Method PATTERN_SCALER_GET_COMPUTED_MUL_LEGACY = broadenedae$universalpattern$findMethodQuiet(
            PATTERN_SCALER_CLASS, "getComputedMul", AEProcessingPattern.class, int.class);

    private UniversalPatternScalingSupport() {
    }

    public static boolean isScaledProcessingPattern(IPatternDetails details) {
        return details != null && SCALED_PATTERN_CLASS != null && SCALED_PATTERN_CLASS.isInstance(details);
    }

    public static IPatternDetails unwrapScaledProcessingPattern(IPatternDetails details) {
        if (!isScaledProcessingPattern(details) || SCALED_GET_ORIGINAL == null) {
            return details;
        }
        return (IPatternDetails) broadenedae$universalpattern$invoke(SCALED_GET_ORIGINAL, details);
    }

    public static long getRequestedMultiplier(IPatternDetails details) {
        if (!isScaledProcessingPattern(details) || SCALED_MULTIPLIER_FIELD == null) {
            return 1L;
        }
        try {
            return SCALED_MULTIPLIER_FIELD.getLong(details);
        } catch (IllegalAccessException exception) {
            throw new RuntimeException("Failed to read the optional scaled pattern multiplier", exception);
        }
    }

    public static IPatternDetails createScaledProcessingPattern(AEProcessingPattern pattern, long multiplier) {
        if (pattern == null || multiplier <= 1L || PATTERN_SCALER_CREATE_SCALED == null) {
            return pattern;
        }
        return (IPatternDetails) broadenedae$universalpattern$invoke(PATTERN_SCALER_CREATE_SCALED, null, pattern,
                multiplier);
    }

    public static boolean allowsScaling(IPatternDetails details) {
        var resolved = broadenedae$universalpattern$resolveScalingPattern(details);
        if (resolved instanceof UniversalSlottedPatternDetails slottedPattern) {
            return slottedPattern.eap$allowScaling();
        }
        if (resolved == null || AWARE_PATTERN_CLASS == null || AWARE_ALLOW_SCALING == null
                || !AWARE_PATTERN_CLASS.isInstance(resolved)) {
            return false;
        }
        return (Boolean) broadenedae$universalpattern$invoke(AWARE_ALLOW_SCALING, resolved);
    }

    public static int getScalingLimit(IPatternDetails details) {
        var resolved = broadenedae$universalpattern$resolveScalingPattern(details);
        if (resolved instanceof UniversalSlottedPatternDetails slottedPattern) {
            return slottedPattern.eap$getMultiplierLimit();
        }
        if (resolved == null || AWARE_PATTERN_CLASS == null || AWARE_GET_MULTIPLIER_LIMIT == null
                || !AWARE_PATTERN_CLASS.isInstance(resolved)) {
            return 0;
        }
        return ((Number) broadenedae$universalpattern$invoke(AWARE_GET_MULTIPLIER_LIMIT, resolved)).intValue();
    }

    public static void setScalingState(IPatternDetails details, boolean allowScaling, int multiplierLimit) {
        var resolved = broadenedae$universalpattern$resolveScalingPattern(details);
        if (resolved instanceof UniversalSlottedPatternDetails slottedPattern) {
            slottedPattern.eap$setAllowScaling(allowScaling);
            slottedPattern.eap$setMultiplierLimit(multiplierLimit);
            return;
        }
        if (resolved == null || AWARE_PATTERN_CLASS == null || AWARE_SET_ALLOW_SCALING == null
                || AWARE_SET_MULTIPLIER_LIMIT == null || !AWARE_PATTERN_CLASS.isInstance(resolved)) {
            return;
        }
        broadenedae$universalpattern$invoke(AWARE_SET_ALLOW_SCALING, resolved, allowScaling);
        broadenedae$universalpattern$invoke(AWARE_SET_MULTIPLIER_LIMIT, resolved, multiplierLimit);
    }

    public static boolean providerAllowsScaling(Object holder) {
        if (holder == null) {
            return false;
        }
        // EAEP 1.6+ exposes only the provider limit; a non-zero limit is the available
        // statement that the provider may use smart doubling at all.
        if (HOLDER_PATTERN_CLASS != null && HOLDER_GET_PROVIDER_LIMIT != null
                && HOLDER_PATTERN_CLASS.isInstance(holder)) {
            return getProviderScalingLimit(holder) > 0;
        }
        // EAEP 1.4.x/1.5.x exposes the boolean directly.
        if (OLD_SMART_DOUBLING_CLASS != null && OLD_SMART_DOUBLING_GET != null
                && OLD_SMART_DOUBLING_CLASS.isInstance(holder)) {
            return (Boolean) broadenedae$universalpattern$invoke(OLD_SMART_DOUBLING_GET, holder);
        }
        return false;
    }

    public static int getProviderScalingLimit(Object holder) {
        if (holder == null || HOLDER_PATTERN_CLASS == null || HOLDER_GET_PROVIDER_LIMIT == null
                || !HOLDER_PATTERN_CLASS.isInstance(holder)) {
            return 0;
        }
        return ((Number) broadenedae$universalpattern$invoke(HOLDER_GET_PROVIDER_LIMIT, holder)).intValue();
    }

    public static int computeProviderMultiplier(AEProcessingPattern processingPattern, int providerLimit) {
        Method computedMul = PATTERN_SCALER_GET_COMPUTED_MUL != null
                ? PATTERN_SCALER_GET_COMPUTED_MUL
                : PATTERN_SCALER_GET_COMPUTED_MUL_LEGACY;
        if (processingPattern == null || providerLimit <= 0 || computedMul == null) {
            return providerLimit;
        }
        return ((Number) broadenedae$universalpattern$invoke(computedMul, null, processingPattern, providerLimit))
                .intValue();
    }

    private static IPatternDetails broadenedae$universalpattern$resolveScalingPattern(IPatternDetails details) {
        IPatternDetails current = details;
        while (current != null) {
            if (current instanceof UniversalSlottedPatternDetails) {
                return current;
            }
            if (current instanceof UniversalPatternDetails) {
                return current;
            }
            if (current instanceof StableResolvedPatternDetails stableResolvedPattern) {
                current = stableResolvedPattern.delegate();
                continue;
            }
            if (current instanceof WrappedPatternDetails wrappedPattern) {
                current = wrappedPattern.delegate();
                continue;
            }
            if (current instanceof SlottedPatternDetails slottedPattern) {
                current = slottedPattern.delegate();
                continue;
            }
            if (isScaledProcessingPattern(current)) {
                current = unwrapScaledProcessingPattern(current);
                continue;
            }
            return current;
        }
        return null;
    }

    private static Class<?> broadenedae$universalpattern$loadClass(String className) {
        try {
            return Class.forName(className, false, UniversalPatternScalingSupport.class.getClassLoader());
        } catch (ClassNotFoundException exception) {
            return null;
        }
    }

    /**
     * Looks up a member of an optional compat class. A missing member degrades the smart-doubling
     * integration to "off" (with one warning) instead of failing this class' initializer, which
     * would take every unrelated universal-pattern path down with it.
     */
    private static Method broadenedae$universalpattern$findMethod(Class<?> owner, String name, Class<?>... parameterTypes) {
        if (owner == null) {
            return null;
        }
        try {
            return owner.getMethod(name, parameterTypes);
        } catch (NoSuchMethodException exception) {
            BroadenedAeMod.LOGGER.warn("ExtendedAE+ smart doubling is unavailable: {} has no {}().",
                    owner.getName(), name);
            return null;
        }
    }

    private static Method broadenedae$universalpattern$findMethodQuiet(Class<?> owner, String name,
            Class<?>... parameterTypes) {
        if (owner == null) {
            return null;
        }
        try {
            return owner.getMethod(name, parameterTypes);
        } catch (NoSuchMethodException exception) {
            return null;
        }
    }

    private static Field broadenedae$universalpattern$findField(Class<?> owner, String name) {
        if (owner == null) {
            return null;
        }
        try {
            Field field = owner.getDeclaredField(name);
            field.setAccessible(true);
            return field;
        } catch (NoSuchFieldException exception) {
            BroadenedAeMod.LOGGER.warn("ExtendedAE+ smart doubling is unavailable: {} has no {} field.",
                    owner.getName(), name);
            return null;
        }
    }

    private static Object broadenedae$universalpattern$invoke(Method method, Object owner, Object... args) {
        try {
            return method.invoke(owner, args);
        } catch (IllegalAccessException | InvocationTargetException exception) {
            throw new RuntimeException("Failed to invoke optional method: " + method, exception);
        }
    }
}
