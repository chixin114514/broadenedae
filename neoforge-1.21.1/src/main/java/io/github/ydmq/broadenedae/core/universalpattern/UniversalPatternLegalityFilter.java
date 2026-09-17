package io.github.ydmq.broadenedae.core.universalpattern;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.WeakHashMap;

import com.gregtechceu.gtceu.api.capability.recipe.FluidRecipeCapability;
import com.gregtechceu.gtceu.api.capability.recipe.IRecipeCapabilityHolder;
import com.gregtechceu.gtceu.api.capability.recipe.IRecipeHandler;
import com.gregtechceu.gtceu.api.capability.recipe.IO;
import com.gregtechceu.gtceu.api.capability.recipe.ItemRecipeCapability;
import com.gregtechceu.gtceu.api.material.ChemicalHelper;
import com.gregtechceu.gtceu.api.material.material.Material;
import com.gregtechceu.gtceu.api.material.material.info.MaterialFlags;
import com.gregtechceu.gtceu.api.material.material.properties.PropertyKey;
import com.gregtechceu.gtceu.api.material.material.stack.MaterialStack;
import com.gregtechceu.gtceu.api.tag.TagPrefix;
import com.gregtechceu.gtceu.api.capability.recipe.RecipeCapability;
import com.gregtechceu.gtceu.api.machine.MetaMachine;
import com.gregtechceu.gtceu.api.machine.trait.RecipeHandlerList;
import com.gregtechceu.gtceu.api.recipe.kind.GTRecipe;
import com.gregtechceu.gtceu.api.recipe.GTRecipeType;
import com.gregtechceu.gtceu.api.recipe.content.Content;
import com.gregtechceu.gtceu.api.recipe.ingredient.IntProviderIngredient;
import com.gregtechceu.gtceu.api.registry.GTRegistries;
import com.gregtechceu.gtceu.data.material.GTMaterials;
import com.gregtechceu.gtceu.common.item.behavior.IntCircuitBehaviour;
import net.neoforged.neoforge.common.crafting.SizedIngredient;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.crafting.FluidIngredient;
import net.neoforged.neoforge.fluids.crafting.SizedFluidIngredient;

import appeng.api.crafting.IPatternDetails;
import appeng.api.stacks.AEFluidKey;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.GenericStack;
import appeng.crafting.pattern.AEProcessingPattern;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.Level;
import io.github.ydmq.broadenedae.BroadenedAeMod;
import io.github.ydmq.broadenedae.core.nbt.FluidStackData;
import io.github.ydmq.broadenedae.core.nbt.ItemStackData;
import io.github.ydmq.broadenedae.compat.gtceu.WildcardRecipeContext;
import io.github.ydmq.broadenedae.core.universalpattern.reborn.WildcardPatternLogic;
import io.github.ydmq.broadenedae.core.universalpattern.reborn.WildcardPatternMode;
import io.github.ydmq.broadenedae.core.universalpattern.reborn.WildcardRecipeBlacklistSupport;

public final class UniversalPatternLegalityFilter {
    private static final Map<Object, Map<Integer, CacheEntry>> CACHE = Collections.synchronizedMap(new WeakHashMap<>());
    private static final Map<String, List<IPatternDetails>> GLOBAL_CACHE = Collections.synchronizedMap(
            new LinkedHashMap<>(128, 0.75F, true) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<String, List<IPatternDetails>> eldest) {
                    return size() > GLOBAL_CACHE_MAX_ENTRIES;
                }
            });
    private static final Map<Object, Map<String, List<GTRecipe>>> RECIPE_CACHE = Collections
            .synchronizedMap(new WeakHashMap<>());
    private static final Map<Object, Map<String, List<GTRecipe>>> RECIPE_OUTPUT_INDEX_CACHE = Collections
            .synchronizedMap(new WeakHashMap<>());
    private static final int GLOBAL_CACHE_MAX_ENTRIES = 256;
    private static final String RECIPE_TYPE_GTCEU_BENDER = "gtceu:bender";
    private static final String RECIPE_TYPE_GTCEU_FORGE_HAMMER = "gtceu:forge_hammer";
    private static final String RECIPE_TYPE_GTCEU_WIREMILL = "gtceu:wiremill";
    private static final String RECIPE_TYPE_GTCEU_ASSEMBLER = "gtceu:assembler";

    private UniversalPatternLegalityFilter() {
    }

    public static List<IPatternDetails> filterPatterns(Object cacheOwner, int slotIndex, ItemStack wildcardStack,
            List<IPatternDetails> decodedPatterns, boolean fullOutputs, String scopeSignature, Level level) {
        return broadenedae$universalpattern$filterAgainstRecipeList(cacheOwner, slotIndex, wildcardStack,
                decodedPatterns, fullOutputs, scopeSignature, List.of(), level);
    }

    public static List<IPatternDetails> filterPatterns(Object cacheOwner, int slotIndex, ItemStack wildcardStack,
            List<IPatternDetails> decodedPatterns, boolean fullOutputs, String scopeSignature,
            List<WildcardRecipeContext> contexts, boolean hideWhenNoContext, Level level) {
        if (contexts == null || contexts.isEmpty()) {
            return hideWhenNoContext
                    ? List.of()
                    : filterPatterns(cacheOwner, slotIndex, wildcardStack, decodedPatterns, fullOutputs,
                            scopeSignature, level);
        }
        return broadenedae$universalpattern$filterAgainstRecipeList(cacheOwner, slotIndex, wildcardStack,
                decodedPatterns, fullOutputs, scopeSignature, contexts, level);
    }

    public static List<IPatternDetails> filterPatternsWithoutContext(Object cacheOwner, int slotIndex,
            ItemStack wildcardStack, List<IPatternDetails> decodedPatterns, boolean fullOutputs, String scopeSignature) {
        String signature = broadenedae$universalpattern$cacheSignature(wildcardStack, fullOutputs, scopeSignature, List.of());
        String globalSignature = broadenedae$universalpattern$globalCacheSignature(wildcardStack, fullOutputs, List.of());
        return broadenedae$universalpattern$filterPatternsWithoutContext(cacheOwner, slotIndex, decodedPatterns, signature,
                globalSignature, WildcardPatternLogic.on(wildcardStack).getRecipeBlacklist());
    }

    public static List<IPatternDetails> filterLegalPatternsWithoutRecipeBlacklist(Object cacheOwner, int slotIndex,
            ItemStack wildcardStack, List<IPatternDetails> decodedPatterns, boolean fullOutputs, String scopeSignature) {
        String baseSignature = broadenedae$universalpattern$cacheSignatureIgnoringRecipeBlacklist(wildcardStack, fullOutputs,
                scopeSignature, List.of());
        String baseGlobalSignature = broadenedae$universalpattern$globalCacheSignatureIgnoringRecipeBlacklist(wildcardStack,
                fullOutputs, List.of());
        String signature = baseSignature + "|manualRecipeBlacklist=false";
        String globalSignature = baseGlobalSignature + "|manualRecipeBlacklist=false";
        return broadenedae$universalpattern$filterPatternsWithoutContext(cacheOwner, slotIndex, decodedPatterns, signature,
                globalSignature, List.of());
    }

    private static List<IPatternDetails> broadenedae$universalpattern$filterPatternsWithoutContext(Object cacheOwner,
            int slotIndex, List<IPatternDetails> decodedPatterns, String signature, String globalSignature,
            List<String> recipeBlacklist) {
        var slotCache = CACHE.computeIfAbsent(cacheOwner, ignored -> new LinkedHashMap<>());
        var cached = slotCache.get(slotIndex);
        if (cached != null && cached.signature.equals(signature)) {
            return cached.patterns;
        }
        synchronized (GLOBAL_CACHE) {
            var globalCached = GLOBAL_CACHE.get(globalSignature);
            if (globalCached != null) {
                slotCache.put(slotIndex, new CacheEntry(signature, globalCached));
                return globalCached;
            }
        }

        var immutable = broadenedae$universalpattern$filterWithoutContextInternal(decodedPatterns, recipeBlacklist);
        slotCache.put(slotIndex, new CacheEntry(signature, immutable));
        synchronized (GLOBAL_CACHE) {
            GLOBAL_CACHE.put(globalSignature, immutable);
        }
        return immutable;
    }

    public static void prewarmWithoutContext(ItemStack wildcardStack, List<IPatternDetails> decodedPatterns,
            boolean fullOutputs) {
        String globalSignature = broadenedae$universalpattern$globalCacheSignature(wildcardStack, fullOutputs, List.of());
        synchronized (GLOBAL_CACHE) {
            if (GLOBAL_CACHE.containsKey(globalSignature)) {
                return;
            }
        }

        var immutable = broadenedae$universalpattern$filterWithoutContextInternal(decodedPatterns,
                WildcardPatternLogic.on(wildcardStack).getRecipeBlacklist());
        synchronized (GLOBAL_CACHE) {
            GLOBAL_CACHE.put(globalSignature, immutable);
        }
    }

    public static String diagnoseFirstPattern(List<IPatternDetails> decodedPatterns, Level level) {
        if (decodedPatterns.isEmpty()) {
            return "no decoded patterns";
        }

        var details = decodedPatterns.get(0);
        var itemInputs = new ArrayList<ItemStack>();
        var fluidInputs = new ArrayList<FluidStack>();
        broadenedae$universalpattern$collectPatternInputs(details, itemInputs, fluidInputs);

        var lines = new ArrayList<String>();
        lines.add("sample=" + ioFingerprint(details));
        var globalBaseHolder = broadenedae$universalpattern$createHolder(broadenedae$universalpattern$copyItems(itemInputs),
                broadenedae$universalpattern$copyFluids(fluidInputs));
        int globalSearch = 0;
        for (var recipeType : broadenedae$universalpattern$recipeTypes(level)) {
            globalSearch += broadenedae$universalpattern$countSearchMatches(details, recipeType, globalBaseHolder);
        }
        int globalStatic = broadenedae$universalpattern$countStaticMatches(details, broadenedae$universalpattern$getAllRecipes(level),
                itemInputs, fluidInputs);
        lines.add("globalSearch=" + globalSearch + " globalStatic=" + globalStatic);
        return String.join(" | ", lines);
    }

    private static List<IPatternDetails> broadenedae$universalpattern$filterAgainstRecipeList(Object cacheOwner, int slotIndex,
            ItemStack wildcardStack, List<IPatternDetails> decodedPatterns, boolean fullOutputs, String scopeSignature,
            List<WildcardRecipeContext> contexts, Level level) {
        if (level == null) {
            return List.of();
        }

        String signature = broadenedae$universalpattern$cacheSignature(wildcardStack, fullOutputs, scopeSignature, contexts);
        String globalSignature = broadenedae$universalpattern$globalCacheSignature(wildcardStack, fullOutputs, contexts);
        var slotCache = CACHE.computeIfAbsent(cacheOwner, ignored -> new LinkedHashMap<>());
        var cached = slotCache.get(slotIndex);
        if (cached != null && cached.signature.equals(signature)) {
            return cached.patterns;
        }
        synchronized (GLOBAL_CACHE) {
            var globalCached = GLOBAL_CACHE.get(globalSignature);
            if (globalCached != null) {
                slotCache.put(slotIndex, new CacheEntry(signature, globalCached));
                return globalCached;
            }
        }

        var filtered = new ArrayList<IPatternDetails>();
        var seen = new java.util.HashMap<String, IPatternDetails>();
        var legacyBlacklist = WildcardPatternLogic.on(wildcardStack).getRecipeBlacklist();
        var normalizedBlacklist = WildcardRecipeBlacklistSupport.normalize(legacyBlacklist);
        for (var details : decodedPatterns) {
            String fingerprint = ioFingerprint(details);
            if (WildcardRecipeBlacklistSupport.containsAny(normalizedBlacklist, details)) {
                continue;
            }
            if (!broadenedae$universalpattern$isLegalInRecipeList(wildcardStack, details, contexts, level)) {
                continue;
            }
            var previous = seen.putIfAbsent(fingerprint, details);
            if (previous == null) {
                filtered.add(details);
                continue;
            }
            broadenedae$universalpattern$logFingerprintCollision("recipe-list", slotIndex, fingerprint, previous, details);
        }

        var immutable = List.copyOf(filtered);
        slotCache.put(slotIndex, new CacheEntry(signature, immutable));
        synchronized (GLOBAL_CACHE) {
            GLOBAL_CACHE.put(globalSignature, immutable);
        }
        return immutable;
    }

    public static String ioFingerprint(IPatternDetails details) {
        return PatternIoFingerprintSupport.ioFingerprint(details);
    }

    public static boolean isLegalCandidate(ItemStack wildcardStack, IPatternDetails details, Level level) {
        var fixedInputs = broadenedae$universalpattern$fixedProcessingInputs(wildcardStack);
        if (fixedInputs != null) {
            return broadenedae$universalpattern$isLegalCandidate(details, level, fixedInputs);
        }

        IncrementalLegalityCheck check = createIncrementalLegalityCheck(details, level);
        check.advance(Long.MAX_VALUE, Integer.MAX_VALUE);
        return check.isLegal();
    }

    public static boolean isLegalFixedProcessingCandidate(WildcardPatternLogic logic, IPatternDetails details,
            Level level) {
        var fixedInputs = broadenedae$universalpattern$fixedProcessingInputs(logic);
        if (fixedInputs == null) {
            return isLegalCandidate(null, details, level);
        }
        return broadenedae$universalpattern$isLegalCandidate(details, level, fixedInputs);
    }

    public static List<String> matchingFixedProcessingRecipeIds(WildcardPatternLogic logic, IPatternDetails details,
            Level level) {
        var fixedInputs = broadenedae$universalpattern$fixedProcessingInputs(logic);
        if (fixedInputs == null || details == null || level == null) {
            return List.of();
        }

        var matches = new ArrayList<String>();
        for (var recipe : broadenedae$universalpattern$getOutputCandidateRecipes(details, level)) {
            if (broadenedae$universalpattern$matchesExactRecipeIo(recipe,
                    broadenedae$universalpattern$copyItems(fixedInputs.itemInputs()),
                    broadenedae$universalpattern$copyFluids(fixedInputs.fluidInputs()),
                    details)) {
                matches.add(recipe.id.toString());
            }
        }
        return List.copyOf(matches);
    }

    public static boolean shouldValidateFixedProcessingCandidate(IPatternDetails details) {
        if (details == null) {
            return false;
        }

        var itemInputs = new ArrayList<ItemStack>();
        var fluidInputs = new ArrayList<FluidStack>();
        broadenedae$universalpattern$collectPatternInputs(details, itemInputs, fluidInputs);
        for (var stack : itemInputs) {
            if (broadenedae$universalpattern$isGtRecipeSpecificItem(stack)) {
                return true;
            }
        }
        for (var output : details.getOutputs()) {
            if (output != null && output.what() instanceof AEItemKey itemKey
                    && broadenedae$universalpattern$isGtRecipeSpecificItem(itemKey.toStack(1))) {
                return true;
            }
        }
        return !fluidInputs.isEmpty();
    }

    public static IncrementalLegalityCheck createIncrementalLegalityCheck(IPatternDetails details, Level level) {
        return new IncrementalLegalityCheck(details, level);
    }

    public static String itemSignature(List<ItemStack> stacks) {
        var normalized = new ArrayList<String>(stacks.size());
        for (var stack : stacks) {
            if (stack != null && !stack.isEmpty()) {
                normalized.add(broadenedae$universalpattern$normalizeItemStack(stack));
            }
        }
        Collections.sort(normalized);
        return String.join(",", normalized);
    }

    public static String fluidSignature(List<FluidStack> stacks) {
        var normalized = new ArrayList<String>(stacks.size());
        for (var stack : stacks) {
            if (stack != null && !stack.isEmpty()) {
                normalized.add(broadenedae$universalpattern$normalizeFluidStack(stack));
            }
        }
        Collections.sort(normalized);
        return String.join(",", normalized);
    }

    public static Boolean matchesKnownRuleWithoutContext(IPatternDetails details) {
        return broadenedae$universalpattern$matchesKnownRule(details);
    }

    private static boolean broadenedae$universalpattern$isLegal(IPatternDetails details,
            List<WildcardRecipeContext> contexts, Map<String, List<String>> contextBlacklists) {
        for (var context : contexts) {
            if (WildcardRecipeBlacklistSupport.contains(contextBlacklists, context.bindingKey(), details)) {
                continue;
            }
            var ruleMatch = broadenedae$universalpattern$matchesRule(details, context);
            if (ruleMatch != null) {
                if (ruleMatch.booleanValue()) {
                    return true;
                }
                continue;
            }

            if (broadenedae$universalpattern$isLegalForContext(details, context)) {
                return true;
            }
        }
        return false;
    }

    private static Boolean broadenedae$universalpattern$matchesRule(IPatternDetails details,
            WildcardRecipeContext context) {
        var transform = broadenedae$universalpattern$extractSingleItemTransform(details);
        if (transform == null) {
            return null;
        }

        String recipeType = context.recipeType().registryName.toString();
        if (RECIPE_TYPE_GTCEU_BENDER.equals(recipeType)) {
            return broadenedae$universalpattern$matchesBenderPlateRule(transform);
        }
        if (RECIPE_TYPE_GTCEU_FORGE_HAMMER.equals(recipeType)) {
            return broadenedae$universalpattern$matchesForgeHammerRule(transform);
        }
        if (RECIPE_TYPE_GTCEU_WIREMILL.equals(recipeType)) {
            return broadenedae$universalpattern$matchesWiremillRule(transform);
        }
        if (RECIPE_TYPE_GTCEU_ASSEMBLER.equals(recipeType)) {
            return broadenedae$universalpattern$matchesCableInsulationRule(transform);
        }
        return null;
    }

    private static Boolean broadenedae$universalpattern$matchesKnownRule(IPatternDetails details) {
        var transform = broadenedae$universalpattern$extractSingleItemTransform(details);
        if (transform == null) {
            return null;
        }

        var circuitRuleMatch = broadenedae$universalpattern$matchesKnownCircuitRule(transform);
        if (circuitRuleMatch != null) {
            return circuitRuleMatch;
        }
        if (!transform.circuitInputs().isEmpty()) {
            return null;
        }

        var forgeHammerMatch = broadenedae$universalpattern$matchesForgeHammerRule(transform);
        if (forgeHammerMatch != null) {
            return forgeHammerMatch;
        }
        var wiremillMatch = broadenedae$universalpattern$matchesWiremillRule(transform);
        if (wiremillMatch != null) {
            return wiremillMatch;
        }
        return broadenedae$universalpattern$matchesCableInsulationRule(transform);
    }

    private static Boolean broadenedae$universalpattern$matchesKnownCircuitRule(SingleItemTransform transform) {
        if (transform.circuitInputs().isEmpty()) {
            return null;
        }
        if (transform.outputPrefix() == TagPrefix.plate) {
            return broadenedae$universalpattern$matchesBenderPlateRule(transform);
        }
        return null;
    }

    private static Boolean broadenedae$universalpattern$matchesBenderPlateRule(SingleItemTransform transform) {
        if (transform.outputPrefix() != TagPrefix.plate) {
            return null;
        }
        if (!transform.fluidInputs().isEmpty()) {
            return false;
        }
        if (transform.circuitInputs().size() != 1) {
            return false;
        }

        var circuit = transform.circuitInputs().get(0);
        if (circuit.count() != 1 || circuit.configuration() != 1) {
            return false;
        }

        return broadenedae$universalpattern$matchesPlateTransformRule(transform);
    }

    private static Boolean broadenedae$universalpattern$matchesForgeHammerRule(SingleItemTransform transform) {
        if (transform.outputPrefix() != TagPrefix.plate) {
            return null;
        }
        if (!transform.circuitInputs().isEmpty()) {
            return null;
        }
        if (!transform.fluidInputs().isEmpty()) {
            return false;
        }

        return broadenedae$universalpattern$matchesPlateTransformRule(transform);
    }

    private static Boolean broadenedae$universalpattern$matchesPlateTransformRule(SingleItemTransform transform) {
        if (transform.inputPrefix() == TagPrefix.ingot
                && transform.inputCount() == 1
                && transform.outputCount() == 1) {
            return transform.material().hasProperty(PropertyKey.INGOT)
                    && TagPrefix.plate.doGenerateItem(transform.material())
                    && !transform.material().hasFlag(MaterialFlags.NO_SMASHING);
        }

        if (transform.inputPrefix() == TagPrefix.gem
                && transform.inputCount() == 1
                && transform.outputCount() == 1) {
            return transform.material().hasProperty(PropertyKey.GEM)
                    && TagPrefix.plate.doGenerateItem(transform.material())
                    && !transform.material().hasFlag(MaterialFlags.NO_SMASHING);
        }

        return null;
    }

    private static Boolean broadenedae$universalpattern$matchesWiremillRule(SingleItemTransform transform) {
        if (transform.outputPrefix() != TagPrefix.wireFine) {
            return null;
        }
        if (!transform.circuitInputs().isEmpty()) {
            return null;
        }
        if (!transform.fluidInputs().isEmpty()) {
            return false;
        }

        if (transform.inputPrefix() != TagPrefix.ingot && transform.inputPrefix() != TagPrefix.wireGtSingle) {
            return null;
        }

        if (!transform.material().hasProperty(PropertyKey.INGOT)) {
            return false;
        }

        if (!TagPrefix.wireFine.doGenerateItem(transform.material())) {
            return false;
        }

        return transform.material().hasFlag(MaterialFlags.GENERATE_FINE_WIRE);
    }

    private static Boolean broadenedae$universalpattern$matchesCableInsulationRule(SingleItemTransform transform) {
        if (!transform.circuitInputs().isEmpty()) {
            return null;
        }
        String fluidMaterialName = null;
        long fluidAmount = 0;
        if (transform.fluidInputs().size() == 1) {
            var fluidInput = transform.fluidInputs().get(0);
            if (fluidInput != null && !fluidInput.isEmpty()) {
                var fluidMaterial = ChemicalHelper.getMaterial(fluidInput.getFluid());
                fluidMaterialName = fluidMaterial == null ? null : fluidMaterial.getName();
                fluidAmount = fluidInput.getAmount();
            }
        }

        return CableInsulationRuleSupport.matches(
                transform.inputPrefix().toString(),
                transform.outputPrefix().toString(),
                transform.inputCount(),
                transform.outputCount(),
                transform.material().hasProperty(PropertyKey.INGOT),
                transform.outputPrefix().doGenerateItem(transform.material()),
                fluidMaterialName,
                fluidAmount);
    }

    private static SingleItemTransform broadenedae$universalpattern$extractSingleItemTransform(IPatternDetails details) {
        var itemInputs = new ArrayList<ItemStack>();
        var fluidInputs = new ArrayList<FluidStack>();
        broadenedae$universalpattern$collectPatternInputs(details, itemInputs, fluidInputs);

        ItemStack inputStack = ItemStack.EMPTY;
        var circuitInputs = new ArrayList<CircuitInput>();
        for (var itemInput : itemInputs) {
            if (itemInput == null || itemInput.isEmpty()) {
                continue;
            }
            if (broadenedae$universalpattern$isIntegratedCircuit(itemInput)) {
                circuitInputs.add(new CircuitInput(
                        IntCircuitBehaviour.getCircuitConfiguration(itemInput),
                        itemInput.getCount()));
                continue;
            }
            if (!inputStack.isEmpty()) {
                return null;
            }
            inputStack = itemInput;
        }
        if (inputStack.isEmpty()) {
            return null;
        }

        var outputs = details.getOutputs();
        if (outputs.size() != 1 || outputs.get(0) == null
                || !(outputs.get(0).what() instanceof AEItemKey outputKey)) {
            return null;
        }

        var outputStack = outputKey.toStack((int) Math.min(Integer.MAX_VALUE, outputs.get(0).amount()));
        if (inputStack.isEmpty() || outputStack.isEmpty()) {
            return null;
        }

        TagPrefix inputPrefix = ChemicalHelper.getPrefix(inputStack.getItem());
        TagPrefix outputPrefix = ChemicalHelper.getPrefix(outputStack.getItem());
        MaterialStack inputMaterial = ChemicalHelper.getMaterialStack(inputStack);
        MaterialStack outputMaterial = ChemicalHelper.getMaterialStack(outputStack);
        if (inputPrefix == null || outputPrefix == null || inputMaterial == null || outputMaterial == null) {
            return null;
        }

        Material material = inputMaterial.material();
        if (material == null || material != outputMaterial.material()) {
            return null;
        }

        return new SingleItemTransform(material, inputPrefix, outputPrefix, inputStack.getCount(),
                outputStack.getCount(), List.copyOf(fluidInputs), List.copyOf(circuitInputs));
    }

    private static boolean broadenedae$universalpattern$isLegalInRecipeList(ItemStack wildcardStack,
            IPatternDetails details, List<WildcardRecipeContext> contexts, Level level) {
        var fixedInputs = broadenedae$universalpattern$fixedProcessingInputs(wildcardStack);
        if (fixedInputs != null) {
            return broadenedae$universalpattern$isLegalInRecipeList(details, contexts, level, fixedInputs);
        }
        if (contexts != null && !contexts.isEmpty()) {
            return broadenedae$universalpattern$isLegal(details, contexts, Map.of());
        }
        return broadenedae$universalpattern$isLegalInRecipeList(details, contexts, level);
    }

    private static boolean broadenedae$universalpattern$isLegalInRecipeList(IPatternDetails details,
            List<WildcardRecipeContext> contexts, Level level) {
        var ruleMatch = broadenedae$universalpattern$matchesKnownRule(details);
        if (Boolean.TRUE.equals(ruleMatch)) {
            return true;
        }
        if (Boolean.FALSE.equals(ruleMatch)) {
            return false;
        }

        if (level == null) {
            return Boolean.TRUE.equals(ruleMatch);
        }

        var itemInputs = new ArrayList<ItemStack>();
        var fluidInputs = new ArrayList<FluidStack>();
        broadenedae$universalpattern$collectPatternInputs(details, itemInputs, fluidInputs);
        if (itemInputs.isEmpty() && fluidInputs.isEmpty()) {
            return Boolean.TRUE.equals(ruleMatch);
        }

        return broadenedae$universalpattern$matchesAnyRecipe(details,
                broadenedae$universalpattern$getOutputCandidateRecipes(details, level),
                broadenedae$universalpattern$copyItems(itemInputs),
                broadenedae$universalpattern$copyFluids(fluidInputs));
    }

    private static boolean broadenedae$universalpattern$isLegalInRecipeList(IPatternDetails details,
            List<WildcardRecipeContext> contexts, Level level, PatternInputSnapshot fixedInputs) {
        var ruleMatch = broadenedae$universalpattern$matchesKnownRule(details);
        if (Boolean.TRUE.equals(ruleMatch)
                && broadenedae$universalpattern$allowsKnownRuleShortcut(fixedInputs)) {
            return true;
        }
        if (Boolean.FALSE.equals(ruleMatch)) {
            return false;
        }

        if (fixedInputs.itemInputs().isEmpty() && fixedInputs.fluidInputs().isEmpty()) {
            return false;
        }

        if (contexts != null && !contexts.isEmpty()) {
            for (var context : contexts) {
                if (broadenedae$universalpattern$isLegalForContext(details, context, fixedInputs)) {
                    return true;
                }
            }
            return false;
        }

        if (level == null) {
            return false;
        }

        return broadenedae$universalpattern$matchesAnyRecipe(details,
                broadenedae$universalpattern$getOutputCandidateRecipes(details, level),
                broadenedae$universalpattern$copyItems(fixedInputs.itemInputs()),
                broadenedae$universalpattern$copyFluids(fixedInputs.fluidInputs()));
    }

    private static boolean broadenedae$universalpattern$isLegalForContext(IPatternDetails details,
            WildcardRecipeContext context) {
        var itemInputs = new ArrayList<ItemStack>();
        var fluidInputs = new ArrayList<FluidStack>();
        broadenedae$universalpattern$collectPatternInputs(details, itemInputs, fluidInputs);
        if (itemInputs.isEmpty() && fluidInputs.isEmpty()) {
            return false;
        }

        if (broadenedae$universalpattern$matchesAnyRecipe(details, context, itemInputs, fluidInputs, false)) {
            return true;
        }

        if (context.extraItems().isEmpty() && context.extraFluids().isEmpty()) {
            return false;
        }

        return broadenedae$universalpattern$matchesAnyRecipe(details, context, itemInputs, fluidInputs, true);
    }

    private static boolean broadenedae$universalpattern$isLegalForContext(IPatternDetails details,
            WildcardRecipeContext context, PatternInputSnapshot fixedInputs) {
        if (broadenedae$universalpattern$matchesAnyRecipe(details, context,
                broadenedae$universalpattern$copyItems(fixedInputs.itemInputs()),
                broadenedae$universalpattern$copyFluids(fixedInputs.fluidInputs()), false)) {
            return true;
        }

        if (context.extraItems().isEmpty() && context.extraFluids().isEmpty()) {
            return false;
        }

        return broadenedae$universalpattern$matchesAnyRecipe(details, context,
                broadenedae$universalpattern$copyItems(fixedInputs.itemInputs()),
                broadenedae$universalpattern$copyFluids(fixedInputs.fluidInputs()), true);
    }

    private static boolean broadenedae$universalpattern$matchesAnyRecipe(IPatternDetails details,
            WildcardRecipeContext context, List<ItemStack> baseItemInputs, List<FluidStack> baseFluidInputs,
            boolean includeExtras) {
        var itemInputs = broadenedae$universalpattern$copyItems(baseItemInputs);
        var fluidInputs = broadenedae$universalpattern$copyFluids(baseFluidInputs);
        var extraItems = includeExtras ? broadenedae$universalpattern$copyItems(context.extraItems()) : List.<ItemStack>of();
        var extraFluids = includeExtras ? broadenedae$universalpattern$copyFluids(context.extraFluids()) : List.<FluidStack>of();

        for (var recipe : broadenedae$universalpattern$getRecipesForContext(context)) {
            if (broadenedae$universalpattern$inputsMatch(recipe, itemInputs, fluidInputs, extraItems, extraFluids)
                    && broadenedae$universalpattern$outputsMatch(recipe, details)) {
                return true;
            }
        }
        return false;
    }

    private static boolean broadenedae$universalpattern$matchesAnyRecipe(IPatternDetails details, List<GTRecipe> recipes,
            List<ItemStack> itemInputs, List<FluidStack> fluidInputs) {
        for (var recipe : recipes) {
            if (broadenedae$universalpattern$matchesExactRecipeIo(recipe, itemInputs, fluidInputs, details)) {
                return true;
            }
        }
        return false;
    }

    private static boolean broadenedae$universalpattern$matchesAnyRecipeType(IPatternDetails details, Level level,
            List<ItemStack> itemInputs, List<FluidStack> fluidInputs) {
        var holder = broadenedae$universalpattern$createHolder(itemInputs, fluidInputs);
        for (var recipeType : broadenedae$universalpattern$recipeTypes(level)) {
            if (broadenedae$universalpattern$matchesRecipeTypeSearch(details, recipeType, holder)) {
                return true;
            }
        }
        return broadenedae$universalpattern$matchesAnyRecipe(details,
                broadenedae$universalpattern$getOutputCandidateRecipes(details, level),
                itemInputs, fluidInputs);
    }

    private static boolean broadenedae$universalpattern$matchesRecipeTypeSearch(IPatternDetails details, GTRecipeType recipeType,
            IRecipeCapabilityHolder holder) {
        if (holder == null) {
            return false;
        }

        final java.util.Iterator<GTRecipe> iterator;
        try {
            iterator = recipeType.searchRecipe(holder, candidate -> true);
        } catch (Throwable throwable) {
            BroadenedAeMod.LOGGER.warn(
                    "Skipping GT searchRecipe legality probe for recipe type {} because it threw {}: {}",
                    recipeType.registryName,
                    throwable.getClass().getSimpleName(),
                    throwable.getMessage());
            return false;
        }
        if (iterator == null) {
            return false;
        }

        while (iterator.hasNext()) {
            var recipe = iterator.next();
            if (recipe != null && broadenedae$universalpattern$outputsMatch(recipe, details)) {
                return true;
            }
        }
        return false;
    }

    private static int broadenedae$universalpattern$countSearchMatches(IPatternDetails details, GTRecipeType recipeType,
            IRecipeCapabilityHolder holder) {
        if (holder == null) {
            return 0;
        }

        final java.util.Iterator<GTRecipe> iterator;
        try {
            iterator = recipeType.searchRecipe(holder, candidate -> true);
        } catch (Throwable throwable) {
            BroadenedAeMod.LOGGER.warn(
                    "Skipping GT searchRecipe diagnostics for recipe type {} because it threw {}: {}",
                    recipeType.registryName,
                    throwable.getClass().getSimpleName(),
                    throwable.getMessage());
            return 0;
        }
        if (iterator == null) {
            return 0;
        }

        int count = 0;
        while (iterator.hasNext()) {
            var recipe = iterator.next();
            if (recipe != null && broadenedae$universalpattern$outputsMatch(recipe, details)) {
                count++;
            }
        }
        return count;
    }

    private static int broadenedae$universalpattern$countStaticMatches(IPatternDetails details, List<GTRecipe> recipes,
            List<ItemStack> itemInputs, List<FluidStack> fluidInputs) {
        int count = 0;
        for (var recipe : recipes) {
            if (broadenedae$universalpattern$matchesExactRecipeIo(recipe,
                    broadenedae$universalpattern$copyItems(itemInputs),
                    broadenedae$universalpattern$copyFluids(fluidInputs),
                    details)) {
                count++;
            }
        }
        return count;
    }

    /**
     * GTCEu recipe types are a custom NeoForge registry; the registry instance is reached through
     * the level instead of the (removed) {@code GTRegistries.RECIPE_TYPES} static field.
     */
    private static Iterable<GTRecipeType> broadenedae$universalpattern$recipeTypes(Level level) {
        if (level == null) {
            return List.of();
        }
        return level.registryAccess()
                .registry(GTRegistries.RECIPE_TYPE_REGISTRY)
                .map(registry -> (Iterable<GTRecipeType>) registry)
                .orElseGet(List::of);
    }

    private static List<GTRecipe> broadenedae$universalpattern$getRecipesForContext(WildcardRecipeContext context) {
        if (!(context.machine() instanceof MetaMachine metaMachine)) {
            return List.of();
        }

        var level = metaMachine.getLevel();
        if (level == null) {
            return List.of();
        }

        var recipeManager = level.getRecipeManager();
        var managerCache = RECIPE_CACHE.computeIfAbsent(recipeManager, ignored -> new LinkedHashMap<>());
        String recipeTypeKey = context.recipeType().registryName.toString();
        var cached = managerCache.get(recipeTypeKey);
        if (cached != null) {
            return cached;
        }

        var recipes = recipeManager.getAllRecipesFor(context.recipeType()).stream()
                .map(RecipeHolder::value)
                .toList();
        managerCache.put(recipeTypeKey, recipes);
        return recipes;
    }

    private static List<GTRecipe> broadenedae$universalpattern$getAllRecipes(Level level) {
        var recipeManager = level.getRecipeManager();
        var managerCache = RECIPE_CACHE.computeIfAbsent(recipeManager, ignored -> new LinkedHashMap<>());
        var cached = managerCache.get("*");
        if (cached != null) {
            return cached;
        }

        var recipes = new ArrayList<GTRecipe>();
        for (var recipeType : broadenedae$universalpattern$recipeTypes(level)) {
            recipeManager.getAllRecipesFor(recipeType).stream()
                    .map(RecipeHolder::value)
                    .forEach(recipes::add);
        }

        var immutable = List.copyOf(recipes);
        managerCache.put("*", immutable);
        return immutable;
    }

    private static List<GTRecipe> broadenedae$universalpattern$getOutputCandidateRecipes(IPatternDetails details,
            Level level) {
        if (details == null || level == null) {
            return List.of();
        }

        var outputKeys = broadenedae$universalpattern$patternOutputKeys(details);
        if (outputKeys.isEmpty()) {
            return List.of();
        }

        Map<String, List<GTRecipe>> index = broadenedae$universalpattern$getRecipeOutputIndex(level);
        List<GTRecipe> candidates = null;
        for (var outputKey : outputKeys) {
            var indexed = index.get(outputKey);
            if (indexed == null || indexed.isEmpty()) {
                return List.of();
            }
            if (candidates == null || indexed.size() < candidates.size()) {
                candidates = indexed;
            }
        }
        return candidates == null ? List.of() : candidates;
    }

    private static Map<String, List<GTRecipe>> broadenedae$universalpattern$getRecipeOutputIndex(Level level) {
        var recipeManager = level.getRecipeManager();
        synchronized (RECIPE_OUTPUT_INDEX_CACHE) {
            var cached = RECIPE_OUTPUT_INDEX_CACHE.get(recipeManager);
            if (cached != null) {
                return cached;
            }
        }

        var mutable = new LinkedHashMap<String, List<GTRecipe>>();
        for (var recipe : broadenedae$universalpattern$getAllRecipes(level)) {
            for (var outputKey : broadenedae$universalpattern$recipeOutputKeys(recipe)) {
                mutable.computeIfAbsent(outputKey, ignored -> new ArrayList<>()).add(recipe);
            }
        }

        var immutable = new LinkedHashMap<String, List<GTRecipe>>();
        for (var entry : mutable.entrySet()) {
            immutable.put(entry.getKey(), List.copyOf(entry.getValue()));
        }
        var result = Map.copyOf(immutable);
        synchronized (RECIPE_OUTPUT_INDEX_CACHE) {
            RECIPE_OUTPUT_INDEX_CACHE.put(recipeManager, result);
        }
        return result;
    }

    private static IRecipeCapabilityHolder broadenedae$universalpattern$createHolder(List<ItemStack> itemInputs,
            List<FluidStack> fluidInputs) {
        if (itemInputs.isEmpty() && fluidInputs.isEmpty()) {
            return null;
        }

        return new SyntheticRecipeCapabilityHolder(
                broadenedae$universalpattern$inputProxies(itemInputs, fluidInputs),
                broadenedae$universalpattern$inputCapabilities(itemInputs, fluidInputs));
    }

    private static Map<IO, List<RecipeHandlerList>> broadenedae$universalpattern$inputProxies(
            List<ItemStack> itemInputs, List<FluidStack> fluidInputs) {
        var inputProxies = new ArrayList<RecipeHandlerList>();
        if (!itemInputs.isEmpty()) {
            inputProxies.add(RecipeHandlerList.of(IO.IN, new SimpleItemInputHandler(itemInputs)));
        }
        if (!fluidInputs.isEmpty()) {
            inputProxies.add(RecipeHandlerList.of(IO.IN, new SimpleFluidInputHandler(fluidInputs)));
        }
        return Map.of(IO.IN, List.copyOf(inputProxies));
    }

    private static Map<IO, Map<RecipeCapability<?>, List<IRecipeHandler<?>>>> broadenedae$universalpattern$inputCapabilities(
            List<ItemStack> itemInputs, List<FluidStack> fluidInputs) {
        var capabilities = new LinkedHashMap<RecipeCapability<?>, List<IRecipeHandler<?>>>();
        if (!itemInputs.isEmpty()) {
            capabilities.put(ItemRecipeCapability.CAP, List.of(new SimpleItemInputHandler(itemInputs)));
        }
        if (!fluidInputs.isEmpty()) {
            capabilities.put(FluidRecipeCapability.CAP, List.of(new SimpleFluidInputHandler(fluidInputs)));
        }
        return Map.of(IO.IN, Map.copyOf(capabilities));
    }

    static boolean broadenedae$universalpattern$matchesExactRecipeIo(GTRecipe recipe, IPatternDetails details) {
        if (recipe == null || details == null) {
            return false;
        }

        var itemInputs = new ArrayList<ItemStack>();
        var fluidInputs = new ArrayList<FluidStack>();
        broadenedae$universalpattern$collectPatternInputs(details, itemInputs, fluidInputs);
        return broadenedae$universalpattern$matchesExactRecipeIo(recipe, itemInputs, fluidInputs, details);
    }

    private static boolean broadenedae$universalpattern$matchesExactRecipeIo(GTRecipe recipe, List<ItemStack> itemInputs,
            List<FluidStack> fluidInputs, IPatternDetails details) {
        return broadenedae$universalpattern$inputsMatch(recipe, itemInputs, fluidInputs)
                && broadenedae$universalpattern$outputsMatch(recipe, details);
    }

    private static boolean broadenedae$universalpattern$inputsMatch(GTRecipe recipe, List<ItemStack> itemInputs,
            List<FluidStack> fluidInputs) {
        return broadenedae$universalpattern$inputsMatch(recipe, itemInputs, fluidInputs, List.of(), List.of());
    }

    private static boolean broadenedae$universalpattern$inputsMatch(GTRecipe recipe, List<ItemStack> itemInputs,
            List<FluidStack> fluidInputs, List<ItemStack> extraItems, List<FluidStack> extraFluids) {
        var itemRequirements = new ArrayList<PatternRequirementMatcher.Requirement>();
        if (!broadenedae$universalpattern$collectItemRequirements(itemRequirements,
                recipe.getInputContents(ItemRecipeCapability.CAP), true)
                || !broadenedae$universalpattern$collectItemRequirements(itemRequirements,
                        recipe.getTickInputContents(ItemRecipeCapability.CAP), true)) {
            return false;
        }

        var fluidRequirements = new ArrayList<PatternRequirementMatcher.Requirement>();
        if (!broadenedae$universalpattern$collectFluidRequirements(fluidRequirements,
                recipe.getInputContents(FluidRecipeCapability.CAP), true)
                || !broadenedae$universalpattern$collectFluidRequirements(fluidRequirements,
                        recipe.getTickInputContents(FluidRecipeCapability.CAP), true)) {
            return false;
        }

        var baseItemAmounts = broadenedae$universalpattern$collectExactItemAmounts(itemInputs);
        var baseFluidAmounts = broadenedae$universalpattern$collectExactFluidAmounts(fluidInputs);
        if ((extraItems == null || extraItems.isEmpty()) && (extraFluids == null || extraFluids.isEmpty())) {
            return PatternRequirementMatcher.matches(itemRequirements, baseItemAmounts)
                    && PatternRequirementMatcher.matches(fluidRequirements, baseFluidAmounts);
        }

        return PatternRequirementMatcher.matchesWithOptionalExtras(itemRequirements, baseItemAmounts,
                broadenedae$universalpattern$collectExactItemAmounts(extraItems == null ? List.of() : extraItems))
                && PatternRequirementMatcher.matchesWithOptionalExtras(fluidRequirements, baseFluidAmounts,
                        broadenedae$universalpattern$collectExactFluidAmounts(
                                extraFluids == null ? List.of() : extraFluids));
    }

    private static boolean broadenedae$universalpattern$collectItemRequirements(
            List<PatternRequirementMatcher.Requirement> target,
            List<Content> contents,
            boolean input) {
        if (contents == null) {
            return true;
        }
        for (var content : contents) {
            if (content == null || !broadenedae$universalpattern$collectItemRequirements(target, content.content,
                    input && broadenedae$universalpattern$isOptionalContent(content))) {
                return false;
            }
        }
        return true;
    }

    private static boolean broadenedae$universalpattern$collectItemRequirements(
            List<PatternRequirementMatcher.Requirement> target,
            Object content,
            boolean optional) {
        if (content == null) {
            return true;
        }
        if (content instanceof Content recipeContent) {
            return broadenedae$universalpattern$collectItemRequirements(target, recipeContent.content,
                    optional || broadenedae$universalpattern$isOptionalContent(recipeContent));
        }
        if (content instanceof ItemStack stack) {
            if (stack.isEmpty()) {
                return true;
            }
            var optionKeys = List.of(broadenedae$universalpattern$normalizeItemIdentity(stack));
            long amount = Math.max(1L, stack.getCount());
            target.add(broadenedae$universalpattern$createRequirement(optionKeys, amount,
                    broadenedae$universalpattern$isIntegratedCircuit(stack), optional));
            return true;
        }
        if (content instanceof SizedIngredient sized) {
            return broadenedae$universalpattern$collectItemIngredientRequirement(target, sized.ingredient(),
                    Math.max(1L, sized.count()), optional);
        }
        if (content instanceof Ingredient ingredient) {
            return broadenedae$universalpattern$collectItemIngredientRequirement(target, ingredient,
                    Math.max(1L, broadenedae$universalpattern$getRequiredItemCount(ingredient)), optional);
        }
        if (content instanceof java.util.Collection<?> collection) {
            for (var element : collection) {
                if (!broadenedae$universalpattern$collectItemRequirements(target, element, optional)) {
                    return false;
                }
            }
            return true;
        }
        if (content instanceof Object[] array) {
            for (var element : array) {
                if (!broadenedae$universalpattern$collectItemRequirements(target, element, optional)) {
                    return false;
                }
            }
            return true;
        }
        if (content.getClass().isArray()) {
            int length = java.lang.reflect.Array.getLength(content);
            for (int index = 0; index < length; index++) {
                if (!broadenedae$universalpattern$collectItemRequirements(target,
                        java.lang.reflect.Array.get(content, index), optional)) {
                    return false;
                }
            }
            return true;
        }
        return false;
    }

    private static boolean broadenedae$universalpattern$collectItemIngredientRequirement(
            List<PatternRequirementMatcher.Requirement> target, Ingredient ingredient, long amount,
            boolean optional) {
        var options = new java.util.LinkedHashSet<String>();
        boolean hasCircuit = false;
        boolean hasNonCircuit = false;
        for (var candidate : ingredient.getItems()) {
            if (candidate != null && !candidate.isEmpty()) {
                options.add(broadenedae$universalpattern$normalizeItemIdentity(candidate));
                if (broadenedae$universalpattern$isIntegratedCircuit(candidate)) {
                    hasCircuit = true;
                } else {
                    hasNonCircuit = true;
                }
            }
        }
        if (options.isEmpty()) {
            return false;
        }
        target.add(broadenedae$universalpattern$createRequirement(List.copyOf(options), amount,
                hasCircuit && !hasNonCircuit, optional));
        return true;
    }

    private static boolean broadenedae$universalpattern$collectFluidRequirements(
            List<PatternRequirementMatcher.Requirement> target,
            List<Content> contents,
            boolean input) {
        if (contents == null) {
            return true;
        }
        for (var content : contents) {
            if (content == null || !broadenedae$universalpattern$collectFluidRequirements(target, content.content,
                    input && broadenedae$universalpattern$isOptionalContent(content))) {
                return false;
            }
        }
        return true;
    }

    private static boolean broadenedae$universalpattern$collectFluidRequirements(
            List<PatternRequirementMatcher.Requirement> target,
            Object content,
            boolean optional) {
        if (content == null) {
            return true;
        }
        if (content instanceof Content recipeContent) {
            return broadenedae$universalpattern$collectFluidRequirements(target, recipeContent.content,
                    optional || broadenedae$universalpattern$isOptionalContent(recipeContent));
        }
        if (content instanceof FluidStack stack) {
            if (stack.isEmpty()) {
                return true;
            }
            target.add(broadenedae$universalpattern$createRequirement(
                    List.of(broadenedae$universalpattern$normalizeFluidIdentity(stack)),
                    Math.max(1L, stack.getAmount()), false, optional));
            return true;
        }
        if (content instanceof SizedFluidIngredient sized) {
            return broadenedae$universalpattern$collectFluidIngredientRequirement(target, sized.ingredient(),
                    Math.max(1L, sized.amount()), optional);
        }
        if (content instanceof FluidIngredient ingredient) {
            return broadenedae$universalpattern$collectFluidIngredientRequirement(target, ingredient, 0L, optional);
        }
        if (content instanceof java.util.Collection<?> collection) {
            for (var element : collection) {
                if (!broadenedae$universalpattern$collectFluidRequirements(target, element, optional)) {
                    return false;
                }
            }
            return true;
        }
        if (content instanceof Object[] array) {
            for (var element : array) {
                if (!broadenedae$universalpattern$collectFluidRequirements(target, element, optional)) {
                    return false;
                }
            }
            return true;
        }
        if (content.getClass().isArray()) {
            int length = java.lang.reflect.Array.getLength(content);
            for (int index = 0; index < length; index++) {
                if (!broadenedae$universalpattern$collectFluidRequirements(target,
                        java.lang.reflect.Array.get(content, index), optional)) {
                    return false;
                }
            }
            return true;
        }
        return false;
    }

    private static boolean broadenedae$universalpattern$collectFluidIngredientRequirement(
            List<PatternRequirementMatcher.Requirement> target, FluidIngredient ingredient, long explicitAmount,
            boolean optional) {
        var options = new java.util.LinkedHashSet<String>();
        long amount = 0L;
        for (var candidate : ingredient.getStacks()) {
            if (candidate != null && !candidate.isEmpty()) {
                options.add(broadenedae$universalpattern$normalizeFluidIdentity(candidate));
                amount = Math.max(amount, candidate.getAmount());
            }
        }
        if (options.isEmpty()) {
            return false;
        }
        target.add(broadenedae$universalpattern$createRequirement(List.copyOf(options),
                Math.max(1L, explicitAmount > 0L ? explicitAmount : amount), false, optional));
        return true;
    }

    private static PatternRequirementMatcher.Requirement broadenedae$universalpattern$createRequirement(
            List<String> optionKeys, long amount, boolean patternOnly, boolean optional) {
        if (patternOnly) {
            return PatternRequirementMatcher.patternOnlyRequirement(optionKeys, amount);
        }
        return optional
                ? PatternRequirementMatcher.optionalRequirement(optionKeys, amount)
                : PatternRequirementMatcher.requirement(optionKeys, amount);
    }

    private static boolean broadenedae$universalpattern$isOptionalContent(Content content) {
        return content != null && content.chance == 0;
    }

    private static java.util.Map<String, Long> broadenedae$universalpattern$collectExactItemAmounts(
            List<ItemStack> stacks) {
        var amounts = new LinkedHashMap<String, Long>();
        for (var stack : stacks) {
            if (stack != null && !stack.isEmpty()) {
                amounts.merge(broadenedae$universalpattern$normalizeItemIdentity(stack),
                        (long) stack.getCount(), Long::sum);
            }
        }
        return amounts;
    }

    private static java.util.Map<String, Long> broadenedae$universalpattern$collectExactFluidAmounts(
            List<FluidStack> stacks) {
        var amounts = new LinkedHashMap<String, Long>();
        for (var stack : stacks) {
            if (stack != null && !stack.isEmpty()) {
                amounts.merge(broadenedae$universalpattern$normalizeFluidIdentity(stack),
                        (long) stack.getAmount(), Long::sum);
            }
        }
        return amounts;
    }

    private static int broadenedae$universalpattern$getRequiredItemCount(Ingredient ingredient) {
        if (ingredient.getCustomIngredient() instanceof IntProviderIngredient intProviderIngredient) {
            return Math.max(1, intProviderIngredient.getCountProvider().getMinValue());
        }

        var items = ingredient.getItems();
        if (items.length > 0) {
            return Math.max(1, items[0].getCount());
        }
        return 1;
    }

    private static List<ItemStack> broadenedae$universalpattern$copyItems(List<ItemStack> stacks) {
        var copies = new ArrayList<ItemStack>(stacks.size());
        for (var stack : stacks) {
            if (stack != null && !stack.isEmpty()) {
                copies.add(stack.copy());
            }
        }
        return copies;
    }

    private static List<FluidStack> broadenedae$universalpattern$copyFluids(List<FluidStack> stacks) {
        var copies = new ArrayList<FluidStack>(stacks.size());
        for (var stack : stacks) {
            if (stack != null && !stack.isEmpty()) {
                copies.add(stack.copy());
            }
        }
        return copies;
    }

    private static boolean broadenedae$universalpattern$sameItemAndTag(ItemStack left, ItemStack right) {
        return left.getItem() == right.getItem()
                && Objects.equals(broadenedae$universalpattern$normalizeTag(ItemStackData.readOrNull(left)),
                        broadenedae$universalpattern$normalizeTag(ItemStackData.readOrNull(right)));
    }

    private static boolean broadenedae$universalpattern$sameFluidAndTag(FluidStack left, FluidStack right) {
        return left.getFluid() == right.getFluid()
                && Objects.equals(FluidStackData.extraTag(left), FluidStackData.extraTag(right));
    }

    private static IRecipeCapabilityHolder broadenedae$universalpattern$createHolder(IPatternDetails details,
            WildcardRecipeContext context, boolean includeExtras) {
        var itemInputs = new ArrayList<ItemStack>();
        var fluidInputs = new ArrayList<FluidStack>();

        broadenedae$universalpattern$collectPatternInputs(details, itemInputs, fluidInputs);
        if (itemInputs.isEmpty() && fluidInputs.isEmpty()) {
            return null;
        }

        if (includeExtras) {
            itemInputs.addAll(context.extraItems());
            fluidInputs.addAll(context.extraFluids());
        }

        return new SyntheticRecipeCapabilityHolder(
                broadenedae$universalpattern$inputProxies(itemInputs, fluidInputs),
                broadenedae$universalpattern$inputCapabilities(itemInputs, fluidInputs));
    }

    private static GTRecipe broadenedae$universalpattern$findMatchingRecipe(IRecipeCapabilityHolder holder,
            WildcardRecipeContext context, IPatternDetails details) {
        if (holder == null) {
            return null;
        }

        var iterator = context.recipeType().getLookup()
                .getRecipeIterator(holder, candidate -> true);
        while (iterator.hasNext()) {
            var candidate = iterator.next();
            if (candidate != null && broadenedae$universalpattern$outputsMatch(candidate, details)) {
                return candidate;
            }
        }
        return null;
    }

    private static void broadenedae$universalpattern$collectPatternInputs(IPatternDetails details, List<ItemStack> itemInputs,
            List<FluidStack> fluidInputs) {
        if (details instanceof UniversalSlottedPatternDetails slottedPattern) {
            details = slottedPattern.delegate();
        }
        if (details instanceof AEProcessingPattern processingPattern) {
            for (var input : ProcessingPatternDefinitionIo.inputs(processingPattern)) {
                broadenedae$universalpattern$addGenericStack(input, itemInputs, fluidInputs);
            }
            return;
        }

        for (var input : details.getInputs()) {
            if (input == null || input.getPossibleInputs().length == 0 || input.getPossibleInputs()[0] == null) {
                continue;
            }

            var template = input.getPossibleInputs()[0];
            broadenedae$universalpattern$addGenericStack(
                    new GenericStack(template.what(), template.amount() * input.getMultiplier()), itemInputs,
                    fluidInputs);
        }
    }

    private static void broadenedae$universalpattern$addGenericStack(GenericStack genericStack, List<ItemStack> itemInputs,
            List<FluidStack> fluidInputs) {
        if (genericStack == null || genericStack.what() == null || genericStack.amount() <= 0) {
            return;
        }

        AEKey key = genericStack.what();
        if (key instanceof AEItemKey itemKey) {
            itemInputs.add(itemKey.toStack((int) Math.min(Integer.MAX_VALUE, genericStack.amount())));
        } else if (key instanceof AEFluidKey fluidKey) {
            fluidInputs.add(fluidKey.toStack((int) Math.min(Integer.MAX_VALUE, genericStack.amount())));
        }
    }

    private static boolean broadenedae$universalpattern$isLegalCandidate(IPatternDetails details, Level level,
            PatternInputSnapshot fixedInputs) {
        if (details == null) {
            return false;
        }

        var ruleMatch = broadenedae$universalpattern$matchesKnownRule(details);
        if (Boolean.TRUE.equals(ruleMatch)
                && broadenedae$universalpattern$allowsKnownRuleShortcut(fixedInputs)) {
            return true;
        }
        if (Boolean.FALSE.equals(ruleMatch)) {
            return false;
        }
        if (level == null || (fixedInputs.itemInputs().isEmpty() && fixedInputs.fluidInputs().isEmpty())) {
            return false;
        }

        return broadenedae$universalpattern$matchesAnyRecipe(details,
                broadenedae$universalpattern$getOutputCandidateRecipes(details, level),
                broadenedae$universalpattern$copyItems(fixedInputs.itemInputs()),
                broadenedae$universalpattern$copyFluids(fixedInputs.fluidInputs()));
    }

    private static PatternInputSnapshot broadenedae$universalpattern$fixedProcessingInputs(ItemStack wildcardStack) {
        if (wildcardStack == null || wildcardStack.isEmpty() || !UniversalPatternSupport.isWildcardPattern(wildcardStack)) {
            return null;
        }
        return broadenedae$universalpattern$fixedProcessingInputs(WildcardPatternLogic.on(wildcardStack));
    }

    private static PatternInputSnapshot broadenedae$universalpattern$fixedProcessingInputs(WildcardPatternLogic logic) {
        if (logic == null
                || logic.getMode() != WildcardPatternMode.PROCESSING
                || logic.usesRecipeExpansion()
                || logic.usesMaterialExpansion()) {
            return null;
        }

        GenericStack[] inputs = logic.getStacks(true, GTMaterials.NULL);
        if (inputs == null || inputs.length == 0) {
            return null;
        }

        var itemInputs = new ArrayList<ItemStack>();
        var fluidInputs = new ArrayList<FluidStack>();
        for (var input : inputs) {
            broadenedae$universalpattern$addGenericStack(input, itemInputs, fluidInputs);
        }
        if (itemInputs.isEmpty() && fluidInputs.isEmpty()) {
            return null;
        }
        return new PatternInputSnapshot(List.copyOf(itemInputs), List.copyOf(fluidInputs));
    }

    private static boolean broadenedae$universalpattern$allowsKnownRuleShortcut(PatternInputSnapshot fixedInputs) {
        return fixedInputs == null || fixedInputs.itemInputs().size() == 1;
    }

    private static boolean broadenedae$universalpattern$outputsMatch(GTRecipe recipe, IPatternDetails details) {
        var itemRequirements = new ArrayList<PatternRequirementMatcher.Requirement>();
        if (!broadenedae$universalpattern$collectItemRequirements(itemRequirements,
                recipe.getOutputContents(ItemRecipeCapability.CAP), false)
                || !broadenedae$universalpattern$collectItemRequirements(itemRequirements,
                        recipe.getTickOutputContents(ItemRecipeCapability.CAP), false)) {
            return false;
        }

        var fluidRequirements = new ArrayList<PatternRequirementMatcher.Requirement>();
        if (!broadenedae$universalpattern$collectFluidRequirements(fluidRequirements,
                recipe.getOutputContents(FluidRecipeCapability.CAP), false)
                || !broadenedae$universalpattern$collectFluidRequirements(fluidRequirements,
                        recipe.getTickOutputContents(FluidRecipeCapability.CAP), false)) {
            return false;
        }

        var itemOutputs = new LinkedHashMap<String, Long>();
        var fluidOutputs = new LinkedHashMap<String, Long>();
        for (var output : details.getOutputs()) {
            if (output == null || output.what() == null || output.amount() <= 0L) {
                continue;
            }
            if (output.what() instanceof AEItemKey itemKey) {
                itemOutputs.merge(broadenedae$universalpattern$normalizeItemIdentity(itemKey,
                        output.amount()), output.amount(), Long::sum);
            } else if (output.what() instanceof AEFluidKey fluidKey) {
                fluidOutputs.merge(broadenedae$universalpattern$normalizeFluidIdentity(fluidKey,
                        output.amount()), output.amount(), Long::sum);
            } else {
                return false;
            }
        }
        if (itemOutputs.isEmpty() && fluidOutputs.isEmpty()) {
            return false;
        }

        return PatternRequirementMatcher.matchesSubset(itemRequirements, itemOutputs)
                && PatternRequirementMatcher.matchesSubset(fluidRequirements, fluidOutputs);
    }

    private static Set<String> broadenedae$universalpattern$patternOutputKeys(IPatternDetails details) {
        var outputKeys = new LinkedHashSet<String>();
        if (details == null) {
            return outputKeys;
        }

        for (var output : details.getOutputs()) {
            if (output == null || output.what() == null || output.amount() <= 0L) {
                continue;
            }
            if (output.what() instanceof AEItemKey itemKey) {
                outputKeys.add(broadenedae$universalpattern$normalizeItemIdentity(itemKey, output.amount()));
            } else if (output.what() instanceof AEFluidKey fluidKey) {
                outputKeys.add(broadenedae$universalpattern$normalizeFluidIdentity(fluidKey, output.amount()));
            }
        }
        return outputKeys;
    }

    private static Set<String> broadenedae$universalpattern$recipeOutputKeys(GTRecipe recipe) {
        var outputKeys = new LinkedHashSet<String>();
        if (recipe == null) {
            return outputKeys;
        }

        var itemRequirements = new ArrayList<PatternRequirementMatcher.Requirement>();
        if (broadenedae$universalpattern$collectItemRequirements(itemRequirements,
                recipe.getOutputContents(ItemRecipeCapability.CAP), false)
                && broadenedae$universalpattern$collectItemRequirements(itemRequirements,
                        recipe.getTickOutputContents(ItemRecipeCapability.CAP), false)) {
            for (var requirement : itemRequirements) {
                outputKeys.addAll(requirement.optionKeys());
            }
        }

        var fluidRequirements = new ArrayList<PatternRequirementMatcher.Requirement>();
        if (broadenedae$universalpattern$collectFluidRequirements(fluidRequirements,
                recipe.getOutputContents(FluidRecipeCapability.CAP), false)
                && broadenedae$universalpattern$collectFluidRequirements(fluidRequirements,
                        recipe.getTickOutputContents(FluidRecipeCapability.CAP), false)) {
            for (var requirement : fluidRequirements) {
                outputKeys.addAll(requirement.optionKeys());
            }
        }
        return outputKeys;
    }

    private static List<String> broadenedae$universalpattern$normalizeRecipeOutputs(GTRecipe recipe) {
        var outputs = new ArrayList<String>();
        broadenedae$universalpattern$addNormalizedRecipeContents(outputs, recipe.getOutputContents(ItemRecipeCapability.CAP));
        broadenedae$universalpattern$addNormalizedRecipeContents(outputs, recipe.getOutputContents(FluidRecipeCapability.CAP));
        Collections.sort(outputs);
        return outputs;
    }

    private static void broadenedae$universalpattern$addNormalizedRecipeContents(List<String> outputs,
            List<Content> contents) {
        for (var content : contents) {
            if (content == null || content.content == null) {
                continue;
            }

            if (content.content instanceof ItemStack itemStack && !itemStack.isEmpty()) {
                outputs.add(broadenedae$universalpattern$normalizeItemStack(itemStack));
            } else if (content.content instanceof FluidStack fluidStack && !fluidStack.isEmpty()) {
                outputs.add(broadenedae$universalpattern$normalizeFluidStack(fluidStack));
            } else if (content.content instanceof SizedIngredient sized
                    && sized.ingredient().getItems().length == 1) {
                outputs.add(broadenedae$universalpattern$normalizeItemStack(sized.ingredient().getItems()[0]));
            } else if (content.content instanceof Ingredient ingredient && ingredient.getItems().length == 1) {
                outputs.add(broadenedae$universalpattern$normalizeItemStack(ingredient.getItems()[0]));
            } else if (content.content instanceof SizedFluidIngredient sizedFluid) {
                broadenedae$universalpattern$normalizeFluidIngredient(sizedFluid.ingredient())
                        .ifPresent(outputs::add);
            } else if (content.content instanceof FluidIngredient fluidIngredient) {
                broadenedae$universalpattern$normalizeFluidIngredient(fluidIngredient).ifPresent(outputs::add);
            }
        }
    }

    private static java.util.Optional<String> broadenedae$universalpattern$normalizeFluidIngredient(
            FluidIngredient ingredient) {
        var stacks = ingredient.getStacks();
        if (stacks.length == 1 && !stacks[0].isEmpty()) {
            return java.util.Optional.of(broadenedae$universalpattern$normalizeFluidStack(stacks[0]));
        }
        return java.util.Optional.empty();
    }

    private static String broadenedae$universalpattern$normalizeItemStack(ItemStack stack) {
        return "item|" + BuiltInRegistries.ITEM.getKey(stack.getItem()) + "|"
                + broadenedae$universalpattern$normalizeTag(ItemStackData.readOrNull(stack)) + "|" + stack.getCount();
    }

    private static String broadenedae$universalpattern$normalizeItemIdentity(ItemStack stack) {
        return "item|" + BuiltInRegistries.ITEM.getKey(stack.getItem()) + "|"
                + broadenedae$universalpattern$normalizeTag(ItemStackData.readOrNull(stack));
    }

    private static String broadenedae$universalpattern$normalizeItemIdentity(AEItemKey key, long amount) {
        return "item|" + key.getId() + "|"
                + broadenedae$universalpattern$normalizeTag(ItemStackData.readOrNull(key.getReadOnlyStack()));
    }

    private static boolean broadenedae$universalpattern$isIntegratedCircuit(ItemStack stack) {
        return stack != null && !stack.isEmpty() && IntCircuitBehaviour.isIntegratedCircuit(stack);
    }

    private static boolean broadenedae$universalpattern$isGtRecipeSpecificItem(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return false;
        }
        if (broadenedae$universalpattern$isIntegratedCircuit(stack)) {
            return true;
        }
        var itemId = BuiltInRegistries.ITEM.getKey(stack.getItem());
        if (itemId == null) {
            return false;
        }
        String namespace = itemId.getNamespace();
        return namespace.equals("gtceu")
                || namespace.equals("gtl")
                || namespace.equals("gregtech");
    }

    private static String broadenedae$universalpattern$normalizeFluidStack(FluidStack stack) {
        return "fluid|" + BuiltInRegistries.FLUID.getKey(stack.getFluid()) + "|"
                + broadenedae$universalpattern$normalizeTag(FluidStackData.extraTag(stack)) + "|" + stack.getAmount();
    }

    private static String broadenedae$universalpattern$normalizeFluidIdentity(FluidStack stack) {
        return "fluid|" + BuiltInRegistries.FLUID.getKey(stack.getFluid()) + "|"
                + broadenedae$universalpattern$normalizeTag(FluidStackData.extraTag(stack));
    }

    private static String broadenedae$universalpattern$normalizeFluidIdentity(AEFluidKey key, long amount) {
        return "fluid|" + key.getId() + "|"
                + broadenedae$universalpattern$normalizeTag(FluidStackData.extraTag(key.toStack(1)));
    }

    private static String broadenedae$universalpattern$normalizeTag(CompoundTag tag) {
        return tag == null || tag.isEmpty() ? "{}" : tag.copy().toString();
    }


    private static void broadenedae$universalpattern$logFingerprintCollision(String phase, int slotIndex,
            String fingerprint, IPatternDetails existing, IPatternDetails duplicate) {
        BroadenedAeMod.LOGGER.info(
                "WPFILTER collision phase={} slot={} fingerprint={} keep={} drop={}",
                phase,
                slotIndex,
                fingerprint,
                broadenedae$universalpattern$describePattern(existing),
                broadenedae$universalpattern$describePattern(duplicate));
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

    private static String broadenedae$universalpattern$cacheSignature(ItemStack wildcardStack, boolean fullOutputs,
            String scopeSignature, List<WildcardRecipeContext> contexts) {
        return broadenedae$universalpattern$cacheSignature(wildcardStack, fullOutputs, scopeSignature, contexts, true);
    }

    private static String broadenedae$universalpattern$cacheSignatureIgnoringRecipeBlacklist(ItemStack wildcardStack,
            boolean fullOutputs, String scopeSignature, List<WildcardRecipeContext> contexts) {
        return broadenedae$universalpattern$cacheSignature(wildcardStack, fullOutputs, scopeSignature, contexts, false);
    }

    private static String broadenedae$universalpattern$cacheSignature(ItemStack wildcardStack, boolean fullOutputs,
            String scopeSignature, List<WildcardRecipeContext> contexts, boolean includeRecipeBlacklist) {
        var contextSignatures = contexts.stream()
                .map(WildcardRecipeContext::signature)
                .sorted()
                .toList();
        String stackIdentity = includeRecipeBlacklist
                ? WildcardPatternLogic.cacheIdentity(wildcardStack)
                : WildcardPatternLogic.cacheIdentityIgnoringRecipeBlacklist(wildcardStack);
        return stackIdentity + "|fullOutputs=" + fullOutputs + "|scope=" + scopeSignature
                + "|contexts=" + String.join(";", contextSignatures);
    }

    private static String broadenedae$universalpattern$globalCacheSignature(ItemStack wildcardStack, boolean fullOutputs,
            List<WildcardRecipeContext> contexts) {
        return broadenedae$universalpattern$globalCacheSignature(wildcardStack, fullOutputs, contexts, true);
    }

    private static String broadenedae$universalpattern$globalCacheSignatureIgnoringRecipeBlacklist(ItemStack wildcardStack,
            boolean fullOutputs, List<WildcardRecipeContext> contexts) {
        return broadenedae$universalpattern$globalCacheSignature(wildcardStack, fullOutputs, contexts, false);
    }

    private static String broadenedae$universalpattern$globalCacheSignature(ItemStack wildcardStack, boolean fullOutputs,
            List<WildcardRecipeContext> contexts, boolean includeRecipeBlacklist) {
        var contextSignatures = contexts.stream()
                .map(WildcardRecipeContext::signature)
                .sorted()
                .toList();
        String stackIdentity = includeRecipeBlacklist
                ? WildcardPatternLogic.cacheIdentity(wildcardStack)
                : WildcardPatternLogic.cacheIdentityIgnoringRecipeBlacklist(wildcardStack);
        return stackIdentity + "|fullOutputs=" + fullOutputs + "|contexts="
                + String.join(";", contextSignatures);
    }

    private static List<IPatternDetails> broadenedae$universalpattern$filterWithoutContextInternal(
            List<IPatternDetails> decodedPatterns, List<String> legacyBlacklist) {
        var filtered = new ArrayList<IPatternDetails>();
        var seen = new java.util.HashMap<String, IPatternDetails>();
        var normalizedBlacklist = WildcardRecipeBlacklistSupport.normalize(legacyBlacklist);
        for (var details : decodedPatterns) {
            String fingerprint = ioFingerprint(details);
            if (WildcardRecipeBlacklistSupport.containsAny(normalizedBlacklist, details)) {
                continue;
            }
            var ruleMatch = broadenedae$universalpattern$matchesKnownRule(details);
            if (Boolean.FALSE.equals(ruleMatch)) {
                continue;
            }

            var previous = seen.putIfAbsent(fingerprint, details);
            if (previous == null) {
                filtered.add(details);
                continue;
            }

            broadenedae$universalpattern$logFingerprintCollision("rules", -1, fingerprint, previous, details);
        }
        return List.copyOf(filtered);
    }

    private record CacheEntry(String signature, List<IPatternDetails> patterns) {
    }

    private record PatternInputSnapshot(List<ItemStack> itemInputs, List<FluidStack> fluidInputs) {
    }

    public static final class IncrementalLegalityCheck {
        private final IPatternDetails details;
        private final List<ItemStack> itemInputs;
        private final List<FluidStack> fluidInputs;
        private final List<GTRecipe> recipes;
        private boolean complete;
        private boolean legal;
        private int recipeIndex;

        private IncrementalLegalityCheck(IPatternDetails details, Level level) {
            this.details = details;
            if (details == null) {
                this.itemInputs = List.of();
                this.fluidInputs = List.of();
                this.recipes = List.of();
                this.complete = true;
                this.legal = false;
                return;
            }

            var ruleMatch = broadenedae$universalpattern$matchesKnownRule(details);
            if (Boolean.TRUE.equals(ruleMatch)) {
                this.itemInputs = List.of();
                this.fluidInputs = List.of();
                this.recipes = List.of();
                this.complete = true;
                this.legal = true;
                return;
            }

            if (Boolean.FALSE.equals(ruleMatch)) {
                this.itemInputs = List.of();
                this.fluidInputs = List.of();
                this.recipes = List.of();
                this.complete = true;
                this.legal = false;
                return;
            }

            var mutableItemInputs = new ArrayList<ItemStack>();
            var mutableFluidInputs = new ArrayList<FluidStack>();
            broadenedae$universalpattern$collectPatternInputs(details, mutableItemInputs, mutableFluidInputs);
            if (mutableItemInputs.isEmpty() && mutableFluidInputs.isEmpty()) {
                this.itemInputs = List.of();
                this.fluidInputs = List.of();
                this.recipes = List.of();
                this.complete = true;
                this.legal = Boolean.TRUE.equals(ruleMatch);
                return;
            }

            this.itemInputs = List.copyOf(mutableItemInputs);
            this.fluidInputs = List.copyOf(mutableFluidInputs);
            this.recipes = level == null
                    ? List.of()
                    : broadenedae$universalpattern$getOutputCandidateRecipes(details, level);
            this.complete = this.recipes.isEmpty();
            this.legal = false;
        }

        public boolean advance(long deadlineNanos, int maxRecipes) {
            int checked = 0;
            while (!this.complete && checked < maxRecipes && System.nanoTime() < deadlineNanos) {
                GTRecipe recipe = this.recipes.get(this.recipeIndex);
                this.recipeIndex++;
                checked++;
                if (broadenedae$universalpattern$matchesExactRecipeIo(recipe, this.itemInputs, this.fluidInputs,
                        this.details)) {
                    this.legal = true;
                    this.complete = true;
                    return true;
                }
                if (this.recipeIndex >= this.recipes.size()) {
                    this.complete = true;
                    return true;
                }
            }
            return this.complete;
        }

        public boolean isComplete() {
            return this.complete;
        }

        public boolean isLegal() {
            return this.complete && this.legal;
        }
    }

    private record SingleItemTransform(Material material, TagPrefix inputPrefix, TagPrefix outputPrefix,
            int inputCount, int outputCount, List<FluidStack> fluidInputs, List<CircuitInput> circuitInputs) {
    }

    private record CircuitInput(int configuration, int count) {
    }

    private record SyntheticRecipeCapabilityHolder(
            Map<IO, List<RecipeHandlerList>> capabilityProxies,
            Map<IO, Map<RecipeCapability<?>, List<IRecipeHandler<?>>>> capabilitiesFlat)
            implements IRecipeCapabilityHolder {
        @Override
        public boolean hasCapabilityProxies() {
            return true;
        }

        @Override
        public Map<IO, List<RecipeHandlerList>> getCapabilitiesProxy() {
            return this.capabilityProxies;
        }

        @Override
        public Map<IO, Map<RecipeCapability<?>, List<IRecipeHandler<?>>>> getCapabilitiesFlat() {
            return this.capabilitiesFlat;
        }
    }

    private static final class SimpleItemInputHandler implements IRecipeHandler<SizedIngredient> {
        private final List<Object> contents;

        private SimpleItemInputHandler(List<ItemStack> contents) {
            this.contents = new ArrayList<>(contents.size());
            this.contents.addAll(contents);
        }

        @Override
        public List<SizedIngredient> handleRecipeInner(IO io, GTRecipe recipe, List<SizedIngredient> left,
                boolean simulate) {
            return List.copyOf(left);
        }

        @Override
        public List<Object> getContents() {
            return this.contents;
        }

        @Override
        public double getTotalContentAmount() {
            long total = 0L;
            for (var content : this.contents) {
                if (content instanceof ItemStack stack) {
                    total += stack.getCount();
                }
            }
            return total;
        }

        @Override
        public int getSize() {
            return this.contents.size();
        }

        @Override
        public RecipeCapability<SizedIngredient> getCapability() {
            return ItemRecipeCapability.CAP;
        }
    }

    private static final class SimpleFluidInputHandler implements IRecipeHandler<SizedFluidIngredient> {
        private final List<Object> contents;

        private SimpleFluidInputHandler(List<FluidStack> contents) {
            this.contents = new ArrayList<>(contents.size());
            this.contents.addAll(contents);
        }

        @Override
        public List<SizedFluidIngredient> handleRecipeInner(IO io, GTRecipe recipe, List<SizedFluidIngredient> left,
                boolean simulate) {
            return List.copyOf(left);
        }

        @Override
        public List<Object> getContents() {
            return this.contents;
        }

        @Override
        public double getTotalContentAmount() {
            long total = 0L;
            for (var content : this.contents) {
                if (content instanceof FluidStack stack) {
                    total += stack.getAmount();
                }
            }
            return total;
        }

        @Override
        public int getSize() {
            return this.contents.size();
        }

        @Override
        public RecipeCapability<SizedFluidIngredient> getCapability() {
            return FluidRecipeCapability.CAP;
        }
    }
}
