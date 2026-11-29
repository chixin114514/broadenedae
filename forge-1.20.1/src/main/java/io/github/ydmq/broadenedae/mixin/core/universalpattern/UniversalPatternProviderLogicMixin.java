package io.github.ydmq.broadenedae.mixin.core.universalpattern;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.google.common.collect.BiMap;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.gen.Invoker;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import appeng.api.config.Actionable;
import appeng.api.config.LockCraftingMode;
import appeng.api.crafting.IPatternDetails;
import appeng.api.crafting.PatternDetailsHelper;
import appeng.api.implementations.blockentities.ICraftingMachine;
import appeng.api.stacks.AEKey;
import appeng.api.networking.crafting.ICraftingProvider;
import appeng.crafting.pattern.AEProcessingPattern;
import appeng.helpers.patternprovider.PatternProviderTarget;
import appeng.helpers.patternprovider.PatternProviderLogic;
import appeng.helpers.patternprovider.PatternProviderLogicHost;
import appeng.util.inv.AppEngInternalInventory;
import io.github.ydmq.broadenedae.BroadenedAeMod;
import io.github.ydmq.broadenedae.compat.gtl.WildcardRecipeContextResolver;
import io.github.ydmq.broadenedae.core.primaryoutput.WrappedPatternDetails;
import io.github.ydmq.broadenedae.core.primaryoutput.PatternDetailsExpander;
import io.github.ydmq.broadenedae.core.universalpattern.UniversalPatternLegalityFilter;
import io.github.ydmq.broadenedae.core.universalpattern.UniversalPatternScalingSupport;
import io.github.ydmq.broadenedae.core.universalpattern.UniversalPatternSupport;
import io.github.ydmq.broadenedae.core.universalpattern.UniversalSlottedPatternDetails;
import io.github.ydmq.broadenedae.core.universalpattern.WildcardPatternCompileService;
import io.github.ydmq.broadenedae.core.universalpattern.reborn.WildcardPatternLogic;
import io.github.ydmq.broadenedae.core.universalpattern.reborn.WildcardPatternMode;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.entity.BlockEntity;
import appeng.api.networking.IManagedGridNode;
import appeng.api.stacks.KeyCounter;

@Mixin(value = PatternProviderLogic.class, priority = 500, remap = false)
public abstract class UniversalPatternProviderLogicMixin {
    @org.spongepowered.asm.mixin.Unique
    private String broadenedae$universalpattern$lastProviderSignature;

    @org.spongepowered.asm.mixin.Unique
    private Set<IPatternDetails> broadenedae$universalpattern$wildcardGeneratedPatterns = Collections
            .newSetFromMap(new IdentityHashMap<>());

    @Shadow
    @Final
    private List<IPatternDetails> patterns;

    @Shadow
    @Final
    private Set<AEKey> patternInputs;

    @Shadow
    @Final
    private AppEngInternalInventory patternInventory;

    @Shadow
    @Final
    private PatternProviderLogicHost host;

    @Shadow
    @Final
    private IManagedGridNode mainNode;

    @Shadow
    @Final
    private List<appeng.api.stacks.GenericStack> sendList;

    @Shadow
    private Direction sendDirection;

    @Shadow
    private int roundRobinIndex;

    @Invoker(value = "getActiveSides", remap = false)
    protected abstract Set<Direction> broadenedae$universalpattern$getActiveSides();

    @Invoker(value = "getCraftingLockedReason", remap = false)
    protected abstract LockCraftingMode broadenedae$universalpattern$getCraftingLockedReason();

    @Invoker(value = "findAdapter", remap = false)
    protected abstract PatternProviderTarget broadenedae$universalpattern$findAdapter(Direction direction);

    @Invoker(value = "isBlocking", remap = false)
    protected abstract boolean broadenedae$universalpattern$isBlocking();

    @Invoker(value = "adapterAcceptsAll", remap = false)
    protected abstract boolean broadenedae$universalpattern$adapterAcceptsAll(PatternProviderTarget target,
            KeyCounter[] inputHolder);

    @Invoker(value = "onPushPatternSuccess", remap = false)
    protected abstract void broadenedae$universalpattern$onPushPatternSuccess(IPatternDetails details);

    @Invoker(value = "sendStacksOut", remap = false)
    protected abstract boolean broadenedae$universalpattern$sendStacksOut();

    @Invoker(value = "addToSendList", remap = false)
    protected abstract void broadenedae$universalpattern$addToSendList(AEKey what, long amount);

    @Inject(method = "updatePatterns", at = @At(value = "INVOKE", target = "Lappeng/api/networking/crafting/ICraftingProvider;requestUpdate(Lappeng/api/networking/IManagedGridNode;)V", shift = At.Shift.BEFORE), remap = false)
    private void broadenedae$universalpattern$filterWildcardPatterns(CallbackInfo ci) {
        long startNanos = System.nanoTime();
        boolean debugEnabled = BroadenedAeMod.LOGGER.isDebugEnabled();
        var blockEntity = this.host.getBlockEntity();
        var level = blockEntity.getLevel();
        if (level == null) {
            return;
        }

        boolean hasWildcardPattern = false;
        for (int slot = 0; slot < this.patternInventory.size(); slot++) {
            if (UniversalPatternSupport.isWildcardPattern(this.patternInventory.getStackInSlot(slot))) {
                hasWildcardPattern = true;
                break;
            }
        }
        if (!hasWildcardPattern) {
            this.broadenedae$universalpattern$lastProviderSignature = null;
            this.broadenedae$universalpattern$wildcardGeneratedPatterns = Collections.newSetFromMap(new IdentityHashMap<>());
            return;
        }

        String providerScope = "provider";
        String providerSignature = broadenedae$universalpattern$buildProviderSignature(providerScope);
        var originalPatterns = List.copyOf(this.patterns);
        @SuppressWarnings("unchecked")
        BiMap<IPatternDetails, Integer> patternSlotMap = (BiMap<IPatternDetails, Integer>) broadenedae$universalpattern$getOptionalField(
                "patternSlotMap", BiMap.class);
        @SuppressWarnings("unchecked")
        BiMap<IPatternDetails, Integer> detailsSlotMap = (BiMap<IPatternDetails, Integer>) broadenedae$universalpattern$getOptionalField(
                "detailsSlotMap", BiMap.class);
        var slotToExistingPatterns = broadenedae$universalpattern$groupPatternsBySlot(originalPatterns, patternSlotMap,
                detailsSlotMap, this.patternInventory, level);
        var unmatchedPatterns = broadenedae$universalpattern$collectUnmatchedPatterns(originalPatterns, slotToExistingPatterns);

        var rebuiltPatterns = new ArrayList<IPatternDetails>(Math.max(originalPatterns.size(), 16));
        var rebuiltInputs = new LinkedHashSet<AEKey>(Math.max(16, this.patternInputs.size()));
        var rebuiltWildcardPatternSet = Collections.newSetFromMap(new IdentityHashMap<IPatternDetails, Boolean>());
        boolean rebuiltWildcardPatterns = false;

        for (int slot = 0; slot < this.patternInventory.size(); slot++) {
            var stack = this.patternInventory.getStackInSlot(slot);
            if (stack.isEmpty()) {
                continue;
            }

            if (UniversalPatternSupport.isWildcardPattern(stack)) {
                rebuiltWildcardPatterns = true;
                WildcardPatternMode wildcardMode = WildcardPatternLogic.on(stack).getMode();
                var compiled = WildcardPatternCompileService.getOrQueue(level, stack, true, true, providerScope,
                        this, this::broadenedae$universalpattern$requestProviderRefresh);
                if (compiled == null) {
                    if (debugEnabled) {
                        BroadenedAeMod.LOGGER.debug(
                                "Queued wildcard pattern compile for provider slot {} mode {}; exposing ordinary patterns until ready.",
                                slot, wildcardMode);
                    }
                    continue;
                }

                var decodedPatterns = compiled.rawPatterns();
                var contextResolution = WildcardRecipeContextResolver.resolveForPatternProvider(level,
                        this.host.getBlockEntity().getBlockPos(), broadenedae$universalpattern$getActiveSides());
                List<IPatternDetails> filtered = contextResolution.shouldFilter()
                        ? UniversalPatternLegalityFilter.filterPatterns(this, slot, stack, decodedPatterns, true,
                                providerScope + ":" + contextResolution.sideSignature(), contextResolution.contexts(),
                                false, level)
                        : compiled.visiblePatterns();
                IPatternDetails representativePattern = broadenedae$universalpattern$findRepresentativePattern(slot,
                        slotToExistingPatterns);

                if (debugEnabled) {
                    BroadenedAeMod.LOGGER.debug(
                            "WPPROV slot={} mode={} decoded={} filtered={} sampleDecoded={} sampleFiltered={} decodedOutputs={} filteredOutputs={}",
                            slot,
                            wildcardMode,
                            decodedPatterns.size(),
                            filtered.size(),
                            decodedPatterns.isEmpty() ? "none"
                                    : broadenedae$universalpattern$describePattern(decodedPatterns.get(0)),
                            filtered.isEmpty() ? "none"
                                    : broadenedae$universalpattern$describePattern(filtered.get(0)),
                            broadenedae$universalpattern$describeOutputs(decodedPatterns, 12),
                            broadenedae$universalpattern$describeOutputs(filtered, 12));

                    if (filtered.isEmpty() && !decodedPatterns.isEmpty()) {
                        BroadenedAeMod.LOGGER.debug(
                                "Pattern provider wildcard slot {} exposed no legal patterns.",
                                slot);
                    }
                }

                int variantIndex = 0;
                for (var details : filtered) {
                    var exposedDetails = broadenedae$universalpattern$createProviderExposedPattern(slot, details, variantIndex++);
                    if (wildcardMode == WildcardPatternMode.PROCESSING) {
                        broadenedae$universalpattern$applyExposedProviderScalingState(exposedDetails, details,
                                representativePattern);
                    }
                    broadenedae$universalpattern$addPattern(rebuiltPatterns, rebuiltInputs, exposedDetails);
                    rebuiltWildcardPatternSet.add(exposedDetails);
                }
                continue;
            }

            var ordinaryPatterns = slotToExistingPatterns.get(slot);
            if (ordinaryPatterns == null || ordinaryPatterns.isEmpty()) {
                BroadenedAeMod.LOGGER.debug(
                        "Provider wildcard rebuild fell back to unmatched ordinary patterns for slot {} because no direct slot mapping was available.",
                        slot);
                continue;
            }

            for (var details : ordinaryPatterns) {
                broadenedae$universalpattern$addPattern(rebuiltPatterns, rebuiltInputs, details);
            }
        }

        for (var details : unmatchedPatterns) {
            if (details != null && !broadenedae$universalpattern$isWildcardGeneratedPattern(details)) {
                broadenedae$universalpattern$addPattern(rebuiltPatterns, rebuiltInputs, details);
            }
        }

        this.patterns.clear();
        this.patterns.addAll(rebuiltPatterns);
        this.patternInputs.clear();
        this.patternInputs.addAll(rebuiltInputs);
        this.broadenedae$universalpattern$lastProviderSignature = providerSignature;
        this.broadenedae$universalpattern$wildcardGeneratedPatterns = rebuiltWildcardPatternSet;

        if (rebuiltWildcardPatterns) {
            this.mainNode.ifPresent((grid, node) -> grid.getTickManager().wakeDevice(node));
            long elapsedMillis = (System.nanoTime() - startNanos) / 1_000_000L;
            if (debugEnabled && elapsedMillis >= 75L) {
                BroadenedAeMod.LOGGER.debug(
                        "Rebuilt ordinary provider wildcard patterns in {} ms. slots={} exposed={} inputs={}",
                        elapsedMillis, this.patternInventory.size(), rebuiltPatterns.size(), rebuiltInputs.size());
            }
        }
    }

    @Unique
    private void broadenedae$universalpattern$requestProviderRefresh() {
        // The compile finished after updatePatterns() had already skipped this wildcard slot (cache miss on
        // world load). Merely calling ICraftingProvider.requestUpdate() makes the grid re-read the stale
        // `patterns` list, which still lacks the wildcard entries, so the pattern stayed invisible until it was
        // re-inserted. Rebuild the provider's pattern list now that the compile cache is warm; updatePatterns()
        // itself requests the grid update.
        var blockEntity = this.host.getBlockEntity();
        if (blockEntity == null || blockEntity.isRemoved() || blockEntity.getLevel() == null) {
            return;
        }
        ((PatternProviderLogic) (Object) this).updatePatterns();
        this.mainNode.ifPresent((grid, node) -> {
            grid.getCraftingService().refreshNodeCraftingProvider(node);
            grid.getTickManager().wakeDevice(node);
        });
    }

    @Inject(method = "pushPattern", at = @At("HEAD"), cancellable = true, remap = false)
    private void broadenedae$universalpattern$pushEquivalentWrappedPatterns(IPatternDetails requestedDetails,
            KeyCounter[] inputHolder, CallbackInfoReturnable<Boolean> cir) {
        boolean mainActive = this.mainNode.isActive();
        var equivalentPattern = broadenedae$universalpattern$findEquivalentPatternInList(requestedDetails);
        boolean wildcardRequest = broadenedae$universalpattern$isWildcardGeneratedPattern(requestedDetails)
                || broadenedae$universalpattern$isEquivalentWildcardGeneratedRequest(
                        this.broadenedae$universalpattern$wildcardGeneratedPatterns, requestedDetails,
                        equivalentPattern);
        BroadenedAeMod.LOGGER.debug(
                "WPPROV enter sendList={} mainActive={} wildcard={} containsExact={} equivalentFound={} input={} requested={}",
                this.sendList.size(), mainActive, wildcardRequest, this.patterns.contains(requestedDetails),
                equivalentPattern != null,
                broadenedae$universalpattern$describeInputHolder(inputHolder),
                broadenedae$universalpattern$describePatternState(requestedDetails));
        if (!this.sendList.isEmpty() || !mainActive) {
            return;
        }

        if (!wildcardRequest) {
            return;
        }

        if (this.patterns.contains(requestedDetails)) {
            return;
        }

        BroadenedAeMod.LOGGER.debug("WPPROV equivalent found={} requested={} equivalent={}",
                equivalentPattern != null, broadenedae$universalpattern$describePatternState(requestedDetails),
                broadenedae$universalpattern$describePatternState(equivalentPattern));
        if (equivalentPattern == null) {
            return;
        }

        cir.setReturnValue(broadenedae$universalpattern$pushEquivalentPattern(requestedDetails, equivalentPattern,
                inputHolder));
    }

    private void broadenedae$universalpattern$applyExposedProviderScalingState(IPatternDetails exposedDetails,
            IPatternDetails sourceDetails, IPatternDetails representative) {
        var canonical = broadenedae$universalpattern$unwrapPattern(sourceDetails);
        if (!(canonical instanceof AEProcessingPattern processingPattern)) {
            return;
        }

        boolean providerAllowsScaling = UniversalPatternScalingSupport.providerAllowsScaling(this);
        int providerLimit = providerAllowsScaling ? UniversalPatternScalingSupport.getProviderScalingLimit(this) : 0;
        if (providerAllowsScaling) {
            UniversalPatternScalingSupport.setScalingState(exposedDetails, true,
                    UniversalPatternScalingSupport.computeProviderMultiplier(processingPattern, providerLimit));
            return;
        }

        IPatternDetails representativeAware = broadenedae$universalpattern$findSmartDoublingAwarePattern(representative);
        if (representativeAware != null && UniversalPatternScalingSupport.allowsScaling(representativeAware)) {
            UniversalPatternScalingSupport.setScalingState(exposedDetails, true,
                    UniversalPatternScalingSupport.getScalingLimit(representativeAware));
        }
    }

    private static IPatternDetails broadenedae$universalpattern$createProviderExposedPattern(int slot,
            IPatternDetails details, int variantIndex) {
        var canonical = broadenedae$universalpattern$unwrapPattern(details);
        if (!(canonical instanceof AEProcessingPattern)) {
            return details;
        }

        var exposed = UniversalSlottedPatternDetails.of(details, slot,
                "provider:" + variantIndex + ":" + UniversalPatternLegalityFilter.ioFingerprint(canonical), false);
        broadenedae$universalpattern$copyScalingState(details, exposed);
        return exposed;
    }

    private static Integer broadenedae$universalpattern$getWildcardSlot(IPatternDetails details) {
        IPatternDetails current = details;
        while (current != null) {
            if (current instanceof UniversalSlottedPatternDetails slottedPattern) {
                return slottedPattern.slotIndex();
            }
            if (UniversalPatternScalingSupport.isScaledProcessingPattern(current)) {
                current = UniversalPatternScalingSupport.unwrapScaledProcessingPattern(current);
                continue;
            }
            if (current instanceof WrappedPatternDetails wrapped) {
                current = wrapped.delegate();
                continue;
            }
            break;
        }
        return null;
    }

    private static String broadenedae$universalpattern$getVariantKey(IPatternDetails details) {
        IPatternDetails current = details;
        while (current != null) {
            if (current instanceof UniversalSlottedPatternDetails slottedPattern) {
                return slottedPattern.variantKey();
            }
            if (UniversalPatternScalingSupport.isScaledProcessingPattern(current)) {
                current = UniversalPatternScalingSupport.unwrapScaledProcessingPattern(current);
                continue;
            }
            if (current instanceof WrappedPatternDetails wrapped) {
                current = wrapped.delegate();
                continue;
            }
            break;
        }
        return null;
    }

    private static boolean broadenedae$universalpattern$allowsScaling(IPatternDetails details) {
        return UniversalPatternScalingSupport.allowsScaling(details);
    }

    private static int broadenedae$universalpattern$getScalingLimit(IPatternDetails details) {
        return UniversalPatternScalingSupport.getScalingLimit(details);
    }

    private static IPatternDetails broadenedae$universalpattern$unwrapPattern(IPatternDetails details) {
        IPatternDetails current = details;
        while (current != null) {
            if (UniversalPatternScalingSupport.isScaledProcessingPattern(current)) {
                current = UniversalPatternScalingSupport.unwrapScaledProcessingPattern(current);
                continue;
            }

            if (current instanceof UniversalSlottedPatternDetails slottedPattern) {
                current = slottedPattern.delegate();
                continue;
            }

            if (current instanceof WrappedPatternDetails wrapped) {
                current = wrapped.delegate();
                continue;
            }

            return current;
        }

        return details;
    }

    private IPatternDetails broadenedae$universalpattern$findEquivalentPatternInList(IPatternDetails requestedPattern) {
        for (var existingPattern : this.patterns) {
            if (broadenedae$universalpattern$matchesPatternKey(requestedPattern, existingPattern)) {
                return existingPattern;
            }
        }
        return null;
    }

    @Unique
    private static boolean broadenedae$universalpattern$matchesPatternKey(IPatternDetails requestedPattern,
            IPatternDetails existingPattern) {
        if (existingPattern == null || requestedPattern == null) {
            return false;
        }
        if (existingPattern.equals(requestedPattern) || requestedPattern.equals(existingPattern)) {
            return true;
        }

        Integer requestedSlot = broadenedae$universalpattern$getWildcardSlot(requestedPattern);
        Integer existingSlot = broadenedae$universalpattern$getWildcardSlot(existingPattern);
        if (requestedSlot != null || existingSlot != null) {
            if (requestedSlot == null || existingSlot == null || requestedSlot.intValue() != existingSlot.intValue()) {
                return false;
            }
        }

        String requestedVariantKey = broadenedae$universalpattern$getVariantKey(requestedPattern);
        String existingVariantKey = broadenedae$universalpattern$getVariantKey(existingPattern);
        if (requestedVariantKey != null || existingVariantKey != null) {
            if (requestedVariantKey == null || existingVariantKey == null
                    || !requestedVariantKey.equals(existingVariantKey)) {
                return false;
            }
        }

        var canonicalRequested = broadenedae$universalpattern$unwrapPattern(requestedPattern);
        var canonicalExisting = broadenedae$universalpattern$unwrapPattern(existingPattern);
        return canonicalExisting == canonicalRequested || canonicalExisting.equals(canonicalRequested)
                || canonicalRequested.equals(canonicalExisting);
    }

    @Unique
    private static boolean broadenedae$universalpattern$isEquivalentWildcardGeneratedRequest(
            Set<IPatternDetails> wildcardGeneratedPatterns, IPatternDetails requestedPattern,
            IPatternDetails equivalentPattern) {
        return wildcardGeneratedPatterns != null
                && equivalentPattern != null
                && wildcardGeneratedPatterns.contains(equivalentPattern)
                && broadenedae$universalpattern$matchesPatternKey(requestedPattern, equivalentPattern);
    }


    private static IPatternDetails broadenedae$universalpattern$restoreRequestedScaling(IPatternDetails requestedDetails,
            IPatternDetails normalizedPattern) {
        long multiplier = broadenedae$universalpattern$getRequestedMultiplier(requestedDetails);
        if (multiplier <= 1L) {
            return normalizedPattern;
        }

        if (normalizedPattern instanceof UniversalSlottedPatternDetails slottedPattern) {
            var restoredDelegate = broadenedae$universalpattern$restoreRequestedScaling(requestedDetails,
                    slottedPattern.delegate());
            if (restoredDelegate == slottedPattern.delegate()) {
                return normalizedPattern;
            }

            var restored = UniversalSlottedPatternDetails.of(restoredDelegate,
                    slottedPattern.slotIndex(), slottedPattern.variantKey(),
                    slottedPattern.hideIntegratedCircuitsFromInputs());
            broadenedae$universalpattern$copyScalingState(requestedDetails, restored);
            return restored;
        }

        if (!(normalizedPattern instanceof AEProcessingPattern normalizedProcessing)
                || UniversalPatternScalingSupport.isScaledProcessingPattern(normalizedPattern)) {
            return normalizedPattern;
        }

        var restored = UniversalPatternScalingSupport.createScaledProcessingPattern(normalizedProcessing, multiplier);
        broadenedae$universalpattern$copyScalingState(requestedDetails, restored);
        return restored;
    }

    private static long broadenedae$universalpattern$getRequestedMultiplier(IPatternDetails details) {
        IPatternDetails current = details;
        while (current != null) {
            if (UniversalPatternScalingSupport.isScaledProcessingPattern(current)) {
                return UniversalPatternScalingSupport.getRequestedMultiplier(current);
            }

            if (current instanceof UniversalSlottedPatternDetails slottedPattern) {
                current = slottedPattern.delegate();
                continue;
            }

            if (current instanceof WrappedPatternDetails wrapped) {
                current = wrapped.delegate();
                continue;
            }

            break;
        }

        return 1L;
    }

    private static void broadenedae$universalpattern$copyScalingState(IPatternDetails source, IPatternDetails target) {
        if (!UniversalPatternScalingSupport.allowsScaling(source)
                && UniversalPatternScalingSupport.getScalingLimit(source) <= 0) {
            return;
        }

        UniversalPatternScalingSupport.setScalingState(target,
                UniversalPatternScalingSupport.allowsScaling(source),
                UniversalPatternScalingSupport.getScalingLimit(source));
    }
    private static IPatternDetails broadenedae$universalpattern$findSmartDoublingAwarePattern(
            IPatternDetails details) {
        IPatternDetails current = details;
        while (current != null) {
            if (current instanceof UniversalSlottedPatternDetails slottedPattern) {
                return slottedPattern;
            }
            if (UniversalPatternScalingSupport.allowsScaling(current)
                    || UniversalPatternScalingSupport.getScalingLimit(current) > 0) {
                return current;
            }
            if (UniversalPatternScalingSupport.isScaledProcessingPattern(current)) {
                current = UniversalPatternScalingSupport.unwrapScaledProcessingPattern(current);
                continue;
            }
            if (current instanceof WrappedPatternDetails wrapped) {
                current = wrapped.delegate();
                continue;
            }
            break;
        }
        return null;
    }

    private static String broadenedae$universalpattern$describePattern(IPatternDetails details) {
        if (details == null) {
            return "null";
        }

        StringBuilder builder = new StringBuilder(details.getClass().getSimpleName());
        if (UniversalPatternScalingSupport.allowsScaling(details)) {
            builder.append("[allowScaling=true,limit=")
                    .append(UniversalPatternScalingSupport.getScalingLimit(details)).append(']');
        }
        if (UniversalPatternScalingSupport.isScaledProcessingPattern(details)) {
            builder.append("[mult=").append(UniversalPatternScalingSupport.getRequestedMultiplier(details)).append(']');
        }
        return builder.toString();
    }

    private static String broadenedae$universalpattern$describePatternState(IPatternDetails details) {
        if (details == null) {
            return "null";
        }
        return broadenedae$universalpattern$describePattern(details)
                + "{slot=" + broadenedae$universalpattern$getWildcardSlot(details)
                + ",variant=" + broadenedae$universalpattern$getVariantKey(details)
                + ",reqMult=" + broadenedae$universalpattern$getRequestedMultiplier(details)
                + ",base=" + broadenedae$universalpattern$unwrapPattern(details).getClass().getSimpleName()
                + ",fp=" + broadenedae$universalpattern$describePatternFingerprint(details)
                + "}";
    }

    private static String broadenedae$universalpattern$describePatternFingerprint(IPatternDetails details) {
        if (details == null) {
            return "null";
        }
        try {
            return UniversalPatternLegalityFilter.ioFingerprint(details);
        } catch (RuntimeException exception) {
            return details.getClass().getName();
        }
    }

    private static String broadenedae$universalpattern$describeInputHolder(KeyCounter[] inputHolder) {
        if (inputHolder == null) {
            return "null";
        }
        var parts = new ArrayList<String>();
        for (int slot = 0; slot < inputHolder.length; slot++) {
            var counter = inputHolder[slot];
            if (counter == null || counter.isEmpty()) {
                continue;
            }
            parts.add(slot + ":keys=" + counter.size());
        }
        return parts.isEmpty() ? "[]" : parts.toString();
    }

    private static String broadenedae$universalpattern$describeOutputs(List<IPatternDetails> patterns, int limit) {
        var outputs = new ArrayList<String>();
        for (var details : patterns) {
            if (outputs.size() >= limit) {
                break;
            }
            var primaryOutput = details.getPrimaryOutput();
            outputs.add(primaryOutput == null ? "null" : primaryOutput.toString());
        }
        return outputs.toString();
    }

    private String broadenedae$universalpattern$buildProviderSignature(String providerScope) {
        var builder = new StringBuilder(providerScope);
        builder.append("|smartDoubling=")
                .append(UniversalPatternScalingSupport.providerAllowsScaling(this))
                .append('#')
                .append(UniversalPatternScalingSupport.getProviderScalingLimit(this));
        builder.append("|wildcards=");
        for (int slot = 0; slot < this.patternInventory.size(); slot++) {
            var stack = this.patternInventory.getStackInSlot(slot);
            if (!UniversalPatternSupport.isWildcardPattern(stack)) {
                continue;
            }

            builder.append(slot).append('=');
            builder.append(BuiltInRegistries.ITEM.getKey(stack.getItem()));
            builder.append('#').append(stack.getCount());
            builder.append('#').append(WildcardPatternLogic.cacheIdentity(stack));
            builder.append('|');
        }
        return builder.toString();
    }

    private boolean broadenedae$universalpattern$pushEquivalentPattern(IPatternDetails requestedDetails,
            IPatternDetails equivalentPattern, KeyCounter[] inputHolder) {
        BlockEntity blockEntity = this.host.getBlockEntity();
        var level = blockEntity.getLevel();
        if (level == null || broadenedae$universalpattern$getCraftingLockedReason() != LockCraftingMode.NONE) {
            return false;
        }
        IPatternDetails pushedPattern = broadenedae$universalpattern$resolveMatchedPushPattern(requestedDetails,
                equivalentPattern);
        BroadenedAeMod.LOGGER.debug(
                "WPPROV selected requested={} equivalent={} pushed={} input={}",
                broadenedae$universalpattern$describePatternState(requestedDetails),
                broadenedae$universalpattern$describePatternState(equivalentPattern),
                broadenedae$universalpattern$describePatternState(pushedPattern),
                broadenedae$universalpattern$describeInputHolder(inputHolder));
        var canonicalRequested = broadenedae$universalpattern$unwrapPattern(requestedDetails);
        var canonicalEquivalent = broadenedae$universalpattern$unwrapPattern(equivalentPattern);
        String requestedFingerprint = UniversalPatternLegalityFilter.ioFingerprint(canonicalRequested);
        var requestedInputs = broadenedae$universalpattern$collectRequestedInputs(canonicalEquivalent);

        var pushTargets = new ArrayList<broadenedae$universalpattern$PushTarget>();
        for (var side : broadenedae$universalpattern$getActiveSides()) {
            var targetPos = blockEntity.getBlockPos().relative(side);
            var targetBlockEntity = level.getBlockEntity(targetPos);
            var pushSide = side.getOpposite();
            var machine = ICraftingMachine.of(level, targetPos, pushSide, targetBlockEntity);
            boolean machinePresent = machine != null;
            boolean acceptsPlans = machinePresent && machine.acceptsPlans();
            BroadenedAeMod.LOGGER.debug(
                    "WPPROV side={} machinePresent={} acceptsPlans={} targetBe={}",
                    side, machinePresent, acceptsPlans,
                    targetBlockEntity == null ? "<null>" : targetBlockEntity.getClass().getName());
            if (machinePresent && acceptsPlans && machine.pushPattern(pushedPattern, inputHolder, pushSide)) {
                broadenedae$universalpattern$onPushPatternSuccess(requestedDetails);
                BroadenedAeMod.LOGGER.debug(
                        "Pushed ordinary provider wildcard pattern {} through ICraftingMachine on side {}.",
                        requestedFingerprint, side);
                return true;
            }

            var adapter = broadenedae$universalpattern$findAdapter(side);
            if (adapter != null) {
                BroadenedAeMod.LOGGER.debug("WPPROV side={} adapterPresent={}", side,
                        adapter.getClass().getName());
                pushTargets.add(new broadenedae$universalpattern$PushTarget(side, adapter));
            }
        }

        if (!pushedPattern.supportsPushInputsToExternalInventory()) {
            BroadenedAeMod.LOGGER.debug(
                    "Failed ordinary provider wildcard push for {} because the matched pattern does not support external input pushing.",
                    requestedFingerprint);
            return false;
        }

        broadenedae$universalpattern$rearrangeRoundRobin(pushTargets);
        var failureReasons = new ArrayList<String>();
        for (int index = 0; index < pushTargets.size(); index++) {
            var pushTarget = pushTargets.get(index);
            var direction = pushTarget.direction();
            var adapter = pushTarget.target();

            if (broadenedae$universalpattern$isBlocking() && adapter.containsPatternInput(requestedInputs)) {
                failureReasons.add(direction + ":blocking");
                continue;
            }

            if (!broadenedae$universalpattern$adapterAcceptsAll(adapter, inputHolder)) {
                failureReasons.add(direction + ":adapterReject");
                continue;
            }

            pushedPattern.pushInputsToExternalInventory(inputHolder, (what, amount) -> {
                long inserted = adapter.insert(what, amount, Actionable.MODULATE);
                if (inserted < amount) {
                    broadenedae$universalpattern$addToSendList(what, amount - inserted);
                }
            });

            broadenedae$universalpattern$onPushPatternSuccess(requestedDetails);
            this.sendDirection = direction;
            broadenedae$universalpattern$sendStacksOut();
            this.roundRobinIndex += index + 1;
            BroadenedAeMod.LOGGER.debug(
                    "Pushed ordinary provider wildcard pattern {} through adapter on side {}. inputKeys={} leftover={}.",
                    requestedFingerprint, direction, requestedInputs.size(), this.sendList.size());
            return true;
        }

        BroadenedAeMod.LOGGER.debug(
                "Failed ordinary provider wildcard push for {}. sides={} inputKeys={} reasons={}",
                requestedFingerprint, pushTargets.size(), requestedInputs.size(), String.join(",", failureReasons));
        return false;
    }

    @Unique
    private static IPatternDetails broadenedae$universalpattern$resolveMatchedPushPattern(IPatternDetails requestedDetails,
            IPatternDetails equivalentPattern) {
        if (equivalentPattern == null) {
            return requestedDetails;
        }
        return PatternDetailsExpander.restoreRequestedScaling(requestedDetails, equivalentPattern);
    }

    private boolean broadenedae$universalpattern$isWildcardGeneratedPattern(IPatternDetails requestedDetails) {
        boolean debugEnabled = BroadenedAeMod.LOGGER.isDebugEnabled();
        IPatternDetails current = requestedDetails;
        while (current != null) {
            boolean matched = this.broadenedae$universalpattern$wildcardGeneratedPatterns.contains(current);
            if (debugEnabled) {
                BroadenedAeMod.LOGGER.debug("WPMARK check cls={} matched={} desc={}",
                        current.getClass().getName(), matched, broadenedae$universalpattern$describePattern(current));
            }
            if (matched) {
                return true;
            }

            if (UniversalPatternScalingSupport.isScaledProcessingPattern(current)) {
                current = UniversalPatternScalingSupport.unwrapScaledProcessingPattern(current);
                continue;
            }

            if (current instanceof UniversalSlottedPatternDetails slottedPattern) {
                current = slottedPattern.delegate();
                continue;
            }

            if (current instanceof WrappedPatternDetails wrapped) {
                current = wrapped.delegate();
                continue;
            }

            return false;
        }
        return false;
    }

    private IPatternDetails broadenedae$universalpattern$findRepresentativePattern(int slot,
            Map<Integer, List<IPatternDetails>> slotToExistingPatterns) {
        var candidates = slotToExistingPatterns.get(slot);
        if (candidates == null || candidates.isEmpty()) {
            return null;
        }

        for (var candidate : candidates) {
            if (candidate == null || broadenedae$universalpattern$isWildcardGeneratedPattern(candidate)) {
                continue;
            }

            var canonical = broadenedae$universalpattern$unwrapPattern(candidate);
            if (canonical == null || broadenedae$universalpattern$looksLikeEncodedWildcardPattern(canonical)) {
                continue;
            }

            return candidate;
        }

        return null;
    }

    private static boolean broadenedae$universalpattern$looksLikeEncodedWildcardPattern(IPatternDetails details) {
        if (details == null || details.getDefinition() == null) {
            return false;
        }

        return UniversalPatternSupport.isWildcardPattern(details.getDefinition().toStack());
    }

    private static Map<Integer, List<IPatternDetails>> broadenedae$universalpattern$groupPatternsBySlot(
            List<IPatternDetails> patterns, BiMap<IPatternDetails, Integer> patternSlotMap,
            BiMap<IPatternDetails, Integer> detailsSlotMap, AppEngInternalInventory patternInventory,
            net.minecraft.world.level.Level level) {
        var decodedInventorySlots = broadenedae$universalpattern$collectDecodedInventorySlots(patternInventory, level);
        return broadenedae$universalpattern$groupPatternsByInventoryOrder(patterns, patternSlotMap, detailsSlotMap,
                decodedInventorySlots);
    }

    private static Map<Integer, List<IPatternDetails>> broadenedae$universalpattern$groupPatternsByInventoryOrder(
            List<IPatternDetails> patterns, BiMap<IPatternDetails, Integer> patternSlotMap,
            BiMap<IPatternDetails, Integer> detailsSlotMap, List<Integer> decodedInventorySlots) {
        var grouped = new LinkedHashMap<Integer, List<IPatternDetails>>();
        if (patterns == null || patterns.isEmpty()) {
            return grouped;
        }

        var decodedSlotOrder = new LinkedHashMap<Integer, Integer>();
        for (int index = 0; index < decodedInventorySlots.size(); index++) {
            decodedSlotOrder.putIfAbsent(decodedInventorySlots.get(index), index);
        }

        int nextFallbackIndex = 0;
        for (var pattern : patterns) {
            int slotIndex = broadenedae$universalpattern$resolveSlot(pattern, patternSlotMap, detailsSlotMap);
            if (slotIndex < 0) {
                if (nextFallbackIndex >= decodedInventorySlots.size()) {
                    continue;
                }
                slotIndex = decodedInventorySlots.get(nextFallbackIndex);
                nextFallbackIndex++;
            } else {
                Integer resolvedOrder = decodedSlotOrder.get(slotIndex);
                if (resolvedOrder != null && resolvedOrder >= nextFallbackIndex) {
                    nextFallbackIndex = resolvedOrder + 1;
                }
            }

            grouped.computeIfAbsent(slotIndex, ignored -> new ArrayList<>()).add(pattern);
        }
        return grouped;
    }

    private static List<Integer> broadenedae$universalpattern$collectDecodedInventorySlots(
            AppEngInternalInventory patternInventory, net.minecraft.world.level.Level level) {
        if (patternInventory == null || level == null) {
            return List.of();
        }

        var slots = new ArrayList<Integer>();
        for (int slot = 0; slot < patternInventory.size(); slot++) {
            var stack = patternInventory.getStackInSlot(slot);
            if (stack == null || stack.isEmpty()) {
                continue;
            }
            if (PatternDetailsHelper.decodePattern(stack, level) != null) {
                slots.add(slot);
            }
        }
        return List.copyOf(slots);
    }

    private static List<IPatternDetails> broadenedae$universalpattern$collectUnmatchedPatterns(List<IPatternDetails> patterns,
            Map<Integer, List<IPatternDetails>> grouped) {
        if (patterns == null || patterns.isEmpty()) {
            return List.of();
        }

        var matched = Collections.newSetFromMap(new IdentityHashMap<IPatternDetails, Boolean>());
        for (var groupedPatterns : grouped.values()) {
            matched.addAll(groupedPatterns);
        }

        var unmatched = new ArrayList<IPatternDetails>();
        for (var pattern : patterns) {
            if (!matched.contains(pattern)) {
                unmatched.add(pattern);
            }
        }
        return unmatched;
    }

    private static int broadenedae$universalpattern$resolveSlot(IPatternDetails details,
            BiMap<IPatternDetails, Integer> patternSlotMap,
            BiMap<IPatternDetails, Integer> detailsSlotMap) {
        Integer slotIndex = broadenedae$universalpattern$getMappedSlot(patternSlotMap, details);
        if (slotIndex != null) {
            return slotIndex;
        }

        slotIndex = broadenedae$universalpattern$getMappedSlot(detailsSlotMap, details);
        if (slotIndex != null) {
            return slotIndex;
        }

        try {
            Method slotIndexMethod = details.getClass().getMethod("slotIndex");
            Object rawSlotIndex = slotIndexMethod.invoke(details);
            if (rawSlotIndex instanceof Integer integer) {
                return integer;
            }
        } catch (IllegalAccessException | InvocationTargetException | NoSuchMethodException ignored) {
        }

        return -1;
    }

    private static Integer broadenedae$universalpattern$getMappedSlot(BiMap<IPatternDetails, Integer> slotMap,
            IPatternDetails details) {
        if (slotMap == null || details == null) {
            return null;
        }
        if (slotMap.containsKey(details)) {
            return slotMap.get(details);
        }

        var canonicalDetails = broadenedae$universalpattern$unwrapPattern(details);
        for (var entry : slotMap.entrySet()) {
            var canonicalEntry = broadenedae$universalpattern$unwrapPattern(entry.getKey());
            if (canonicalEntry == canonicalDetails || canonicalEntry.equals(canonicalDetails)
                    || canonicalDetails.equals(canonicalEntry)) {
                return entry.getValue();
            }
        }
        return null;
    }

    private Set<AEKey> broadenedae$universalpattern$collectRequestedInputs(IPatternDetails requestedDetails) {
        var inputs = new LinkedHashSet<AEKey>();
        var canonical = broadenedae$universalpattern$unwrapPattern(requestedDetails);
        for (var input : canonical.getInputs()) {
            if (input == null) {
                continue;
            }
            for (var possibleInput : input.getPossibleInputs()) {
                if (possibleInput != null) {
                    inputs.add(possibleInput.what().dropSecondary());
                }
            }
        }
        return inputs;
    }

    private void broadenedae$universalpattern$rearrangeRoundRobin(List<broadenedae$universalpattern$PushTarget> pushTargets) {
        if (pushTargets.isEmpty()) {
            return;
        }
        this.roundRobinIndex %= pushTargets.size();
        for (int index = 0; index < this.roundRobinIndex; index++) {
            pushTargets.add(pushTargets.get(index));
        }
        pushTargets.subList(0, this.roundRobinIndex).clear();
    }

    private record broadenedae$universalpattern$PushTarget(Direction direction, PatternProviderTarget target) {
    }

    private <T> T broadenedae$universalpattern$getOptionalField(String fieldName, Class<T> fieldType) {
        try {
            var field = broadenedae$universalpattern$findField(fieldName);
            field.setAccessible(true);
            return fieldType.cast(field.get(this));
        } catch (IllegalAccessException | NoSuchFieldException ignored) {
            return null;
        }
    }

    private java.lang.reflect.Field broadenedae$universalpattern$findField(String fieldName) throws NoSuchFieldException {
        Class<?> type = this.getClass();
        while (type != null) {
            try {
                return type.getDeclaredField(fieldName);
            } catch (NoSuchFieldException ignored) {
                type = type.getSuperclass();
            }
        }
        throw new NoSuchFieldException(fieldName);
    }

    private static void broadenedae$universalpattern$addPattern(List<IPatternDetails> patterns, Set<AEKey> patternInputs,
            IPatternDetails details) {
        if (details == null) {
            return;
        }

        patterns.add(details);
        for (var input : details.getInputs()) {
            if (input == null) {
                continue;
            }

            for (var possibleInput : input.getPossibleInputs()) {
                if (possibleInput != null) {
                    patternInputs.add(possibleInput.what().dropSecondary());
                }
            }
        }
    }
}
