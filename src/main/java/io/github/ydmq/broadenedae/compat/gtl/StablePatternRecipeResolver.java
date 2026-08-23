package io.github.ydmq.broadenedae.compat.gtl;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import appeng.api.crafting.IPatternDetails;
import com.gregtechceu.gtceu.api.capability.recipe.ItemRecipeCapability;
import com.gregtechceu.gtceu.api.machine.feature.IRecipeLogicMachine;
import com.gregtechceu.gtceu.api.machine.feature.multiblock.IMultiController;
import com.gregtechceu.gtceu.api.recipe.GTRecipe;
import com.gregtechceu.gtceu.common.item.IntCircuitBehaviour;
import io.github.ydmq.broadenedae.BroadenedAeMod;
import io.github.ydmq.broadenedae.compat.gtceu.BroadenedAeGtceuConfig;
import io.github.ydmq.broadenedae.compat.gtceu.StablePatternMetadata;
import io.github.ydmq.broadenedae.compat.gtceu.StableRecipeFactory;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import org.gtlcore.gtlcore.common.machine.multiblock.part.ae.MEPatternBufferPartMachine;

public final class StablePatternRecipeResolver {
    private record CandidateRecipe(GTRecipe recipe, int chanceTier) {
    }

    private StablePatternRecipeResolver() {
    }

    public static GTRecipe resolveRecipe(MEPatternBufferPartMachine machine, ItemStack patternStack, IPatternDetails details) {
        return resolveRecipe(machine, patternStack, details, true);
    }

    public static GTRecipe resolveRecipe(MEPatternBufferPartMachine machine, ItemStack patternStack,
            IPatternDetails details, boolean logMisses) {
        if (machine == null || patternStack == null || patternStack.isEmpty() || details == null
                || machine.getLevel() == null) {
            return null;
        }

        Map<ResourceLocation, CandidateRecipe> candidates = collectCandidateRecipes(machine);
        if (candidates.isEmpty()) {
            return null;
        }

        var targetRecipeId = StablePatternMetadata.readTargetRecipeId(patternStack);
        int taggedChanceTier = StablePatternMetadata.readChanceTier(patternStack);
        if (targetRecipeId != null) {
            var sourceRecipe = candidates.get(targetRecipeId);
            if (sourceRecipe != null) {
                int resolvedChanceTier = taggedChanceTier >= 0 ? taggedChanceTier : sourceRecipe.chanceTier();
                var stableRecipe = StableRecipeFactory.createStableRecipe(sourceRecipe.recipe(),
                        BroadenedAeGtceuConfig.penaltyMultiplier(), resolvedChanceTier);
                if (stableRecipe != null) {
                    return stableRecipe;
                }
            }

            if (logMisses) {
                BroadenedAeMod.LOGGER.warn(
                        "Stable pattern {} requested GT recipe {}, but current GTL controllers do not expose it yet. Controllers={}, candidateRecipes={}, visibleIds={}",
                        patternStack, targetRecipeId, machine.getControllers().size(), candidates.size(),
                        candidates.keySet().stream().map(ResourceLocation::toString).sorted().limit(12)
                                .collect(Collectors.toList()));
            }
            return null;
        }

        List<String> patternInputs = StablePatternMetadata.describePatternInputs(details);
        List<String> patternOutputs = StablePatternMetadata.describePatternOutputs(details);
        if (patternInputs.isEmpty() || patternOutputs.isEmpty()) {
            return null;
        }

        String taggedOutputFingerprint = StablePatternMetadata.readOutputFingerprint(patternStack);
        String patternOutputFingerprint = taggedOutputFingerprint.isBlank()
                ? StablePatternMetadata.fingerprint(patternOutputs)
                : taggedOutputFingerprint;

        var matches = new ArrayList<GTRecipe>();
        for (var candidate : candidates.values()) {
            if (!StableRecipeFactory.hasStableVariant(candidate.recipe())) {
                continue;
            }

            int resolvedChanceTier = taggedChanceTier >= 0 ? taggedChanceTier : candidate.chanceTier();
            var projectedStableRecipe = StableRecipeFactory.createStableRecipe(candidate.recipe(),
                    BroadenedAeGtceuConfig.penaltyMultiplier(), resolvedChanceTier);
            if (projectedStableRecipe == null) {
                continue;
            }

            if (!patternInputs.equals(StablePatternMetadata.describeRecipeInputs(projectedStableRecipe, true))) {
                continue;
            }

            var candidateOutputs = StablePatternMetadata.describeRecipeOutputs(projectedStableRecipe);
            boolean outputsCompatible = patternOutputFingerprint.equals(StablePatternMetadata.fingerprint(candidateOutputs));
            if (!outputsCompatible && taggedOutputFingerprint.isBlank()) {
                outputsCompatible = StablePatternMetadata.outputsMatch(patternOutputs, candidateOutputs);
            }
            if (!outputsCompatible) {
                continue;
            }

            matches.add(projectedStableRecipe);
        }

        if (matches.size() == 1) {
            return matches.get(0);
        }

        if (matches.size() > 1) {
            BroadenedAeMod.LOGGER.info(
                    "Stable pattern {} matched multiple GT recipes by fingerprint and will fall back to GTL default resolution: {}",
                    patternStack, matches.stream().map(recipe -> recipe.id.toString()).toList());
        }
        return null;
    }

    public static boolean canLookUpRecipe(MEPatternBufferPartMachine machine) {
        return machine != null && machine.getLevel() != null && !collectCandidateRecipes(machine).isEmpty();
    }

    public static int getRequiredCircuit(GTRecipe recipe) {
        if (recipe == null) {
            return -1;
        }

        for (var content : recipe.getInputContents(ItemRecipeCapability.CAP)) {
            if (content == null) {
                continue;
            }

            Object rawContent = content.getContent();
            if (!(rawContent instanceof Ingredient ingredient)) {
                continue;
            }

            for (var stack : ingredient.getItems()) {
                if (stack == null || stack.isEmpty() || !IntCircuitBehaviour.isIntegratedCircuit(stack)) {
                    continue;
                }
                return IntCircuitBehaviour.getCircuitConfiguration(stack);
            }
        }

        return -1;
    }

    private static Map<ResourceLocation, CandidateRecipe> collectCandidateRecipes(MEPatternBufferPartMachine machine) {
        var candidates = new LinkedHashMap<ResourceLocation, CandidateRecipe>();
        var recipeManager = machine.getLevel().getRecipeManager();

        for (IMultiController controller : machine.getControllers()) {
            var metaMachine = controller.self();
            if (!(metaMachine instanceof IRecipeLogicMachine recipeLogicMachine)) {
                continue;
            }

            int chanceTier = recipeLogicMachine.getChanceTier();
            for (var recipeType : recipeLogicMachine.getRecipeTypes()) {
                for (GTRecipe recipe : recipeManager.getAllRecipesFor(recipeType)) {
                    candidates.compute(recipe.id, (id, existing) -> {
                        if (existing == null || chanceTier > existing.chanceTier()) {
                            return new CandidateRecipe(recipe, chanceTier);
                        }
                        return existing;
                    });
                }
            }
        }

        return candidates;
    }
}
