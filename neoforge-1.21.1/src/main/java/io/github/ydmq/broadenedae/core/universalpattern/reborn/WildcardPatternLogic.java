package io.github.ydmq.broadenedae.core.universalpattern.reborn;

import appeng.api.crafting.IPatternDetails;
import appeng.api.crafting.PatternDetailsHelper;
import appeng.api.stacks.GenericStack;
import com.gregtechceu.gtceu.api.GTCEuAPI;
import com.gregtechceu.gtceu.api.material.material.Material;
import com.gregtechceu.gtceu.data.material.GTMaterials;
import io.github.ydmq.broadenedae.core.universalpattern.reborn.filter.FlagFilterComponent;
import io.github.ydmq.broadenedae.core.universalpattern.reborn.filter.MaterialFilterComponent;
import io.github.ydmq.broadenedae.core.universalpattern.reborn.filter.PropertyFilterComponent;
import io.github.ydmq.broadenedae.core.universalpattern.reborn.io.AutoDirectIoComponent;
import io.github.ydmq.broadenedae.core.universalpattern.reborn.io.AutoTagIoComponent;
import io.github.ydmq.broadenedae.core.universalpattern.reborn.io.DirectFluidIoComponent;
import io.github.ydmq.broadenedae.core.universalpattern.reborn.io.DirectItemIoComponent;
import io.github.ydmq.broadenedae.core.universalpattern.reborn.io.GtFluidKeyIoComponent;
import io.github.ydmq.broadenedae.core.universalpattern.reborn.io.GtItemPrefixIoComponent;
import io.github.ydmq.broadenedae.core.universalpattern.WildcardPatternPreviewHelper;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Stream;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.nbt.StringTag;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.crafting.ShapelessRecipe;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;
import io.github.ydmq.broadenedae.core.universalpattern.UniversalPatternSupport;
import io.github.ydmq.broadenedae.core.nbt.ItemStackData;

public final class WildcardPatternLogic {
    public static final int SCHEMA_VERSION = 5;
    private static final String CACHED_MATERIALS_KEY = "cached_materials";
    private static final String RECIPE_BLACKLIST_KEY = "recipe_blacklist";
    private static final String CRAFTING_INPUTS_KEY = "crafting_inputs";
    private static final String CRAFTING_OUTPUT_KEY = "crafting_output";
    private static final String CRAFTING_SUBSTITUTE_ITEMS_KEY = "can_substitute_items";
    private static final String CRAFTING_SUBSTITUTE_FLUIDS_KEY = "can_substitute_fluids";
    private static volatile Map<String, Material> materialLookupCache;

    private final ItemStack stack;

    private WildcardPatternLogic(ItemStack stack) {
        this.stack = stack;
    }

    public static WildcardPatternLogic on(ItemStack stack) {
        return new WildcardPatternLogic(stack);
    }

    public ItemStack stack() {
        return this.stack;
    }

    public static String cacheIdentity(ItemStack stack) {
        return cacheIdentity(stack, true);
    }

    public static String cacheIdentityIgnoringRecipeBlacklist(ItemStack stack) {
        return cacheIdentity(stack, false);
    }

    private static String cacheIdentity(ItemStack stack, boolean includeRecipeBlacklist) {
        if (stack == null || stack.isEmpty()) {
            return "empty";
        }

        var builder = new StringBuilder();
        builder.append(net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem()));
        builder.append('#').append(stack.getCount());

        int structuralTagHash = structuralTagHash(ItemStackData.readOrNull(stack), includeRecipeBlacklist);
        if (structuralTagHash != 0) {
            builder.append('#').append(structuralTagHash);
        }

        return builder.toString();
    }

    static int structuralTagHash(@Nullable CompoundTag tag) {
        return structuralTagHash(tag, true);
    }

    static int structuralTagHash(@Nullable CompoundTag tag, boolean includeRecipeBlacklist) {
        if (tag == null || tag.isEmpty()) {
            return 0;
        }
        CompoundTag copy = tag.copy();
        copy.remove(CACHED_MATERIALS_KEY);
        WildcardPatternPreviewHelper.stripCachedPreviewData(copy);
        if (!includeRecipeBlacklist) {
            copy.remove(RECIPE_BLACKLIST_KEY);
        }
        return copy.isEmpty() ? 0 : copy.hashCode();
    }

    public List<WildcardIoComponent> getInputs() {
        return readIoList("inputs");
    }

    public List<WildcardIoComponent> getOutputs() {
        return readIoList("outputs");
    }

    public List<WildcardFilterComponent> getFilters() {
        CompoundTag tag = ItemStackData.read(this.stack);
        ListTag listTag = tag.getList("filters", Tag.TAG_COMPOUND);
        var components = new ArrayList<WildcardFilterComponent>(listTag.size());
        for (Tag entry : listTag) {
            if (entry instanceof CompoundTag compoundTag) {
                WildcardFilterComponent component = readFilter(compoundTag);
                if (component != null) {
                    components.add(component);
                }
            }
        }
        return components;
    }

    public WildcardPatternMode getMode() {
        return UniversalPatternSupport.modeOf(this.stack);
    }

    public List<WildcardCraftingCell> getCraftingInputs() {
        CompoundTag tag = ItemStackData.read(this.stack);
        ListTag listTag = tag.getList(CRAFTING_INPUTS_KEY, Tag.TAG_COMPOUND);
        var cells = new ArrayList<WildcardCraftingCell>(9);
        for (int i = 0; i < 9; i++) {
            if (i < listTag.size() && listTag.get(i) instanceof CompoundTag compoundTag) {
                cells.add(WildcardCraftingCell.deserialize(compoundTag));
            } else {
                cells.add(WildcardCraftingCell.empty());
            }
        }
        return cells;
    }

    public WildcardCraftingCell getCraftingOutput() {
        CompoundTag tag = ItemStackData.read(this.stack);
        if (!tag.contains(CRAFTING_OUTPUT_KEY, Tag.TAG_COMPOUND)) {
            return WildcardCraftingCell.empty();
        }
        return WildcardCraftingCell.deserialize(tag.getCompound(CRAFTING_OUTPUT_KEY));
    }

    public boolean canSubstituteItems() {
        CompoundTag tag = ItemStackData.readOrNull(this.stack);
        return tag == null || !tag.contains(CRAFTING_SUBSTITUTE_ITEMS_KEY, Tag.TAG_BYTE)
                || tag.getBoolean(CRAFTING_SUBSTITUTE_ITEMS_KEY);
    }

    public boolean canSubstituteFluids() {
        CompoundTag tag = ItemStackData.readOrNull(this.stack);
        return tag == null || !tag.contains(CRAFTING_SUBSTITUTE_FLUIDS_KEY, Tag.TAG_BYTE)
                || tag.getBoolean(CRAFTING_SUBSTITUTE_FLUIDS_KEY);
    }

    public List<String> getRecipeBlacklist() {
        return WildcardRecipeBlacklistStorageSupport.readPersistedRecipeBlacklist(ItemStackData.readOrNull(this.stack));
    }

    public ItemStack setRecipeBlacklist(List<String> recipeBlacklist) {
        WildcardPatternPreviewHelper.invalidateCachedPreview(this.stack);
        CompoundTag tag = ItemStackData.read(this.stack);
        tag.putInt("schema_version", SCHEMA_VERSION);
        tag.put(RECIPE_BLACKLIST_KEY, WildcardRecipeBlacklistStorageSupport.writePersistedRecipeBlacklist(recipeBlacklist));
        ItemStackData.write(this.stack, tag);
        return this.stack;
    }

    public ItemStack setInputs(List<WildcardIoComponent> components) {
        WildcardPatternPreviewHelper.invalidateCachedPreview(this.stack);
        writeIoList("inputs", components);
        return this.stack;
    }

    public ItemStack setOutputs(List<WildcardIoComponent> components) {
        WildcardPatternPreviewHelper.invalidateCachedPreview(this.stack);
        writeIoList("outputs", components);
        return this.stack;
    }

    public ItemStack setFilters(List<WildcardFilterComponent> components) {
        WildcardPatternPreviewHelper.invalidateCachedPreview(this.stack);
        CompoundTag tag = ItemStackData.read(this.stack);
        tag.putInt("schema_version", SCHEMA_VERSION);
        ListTag listTag = new ListTag();
        for (WildcardFilterComponent component : components) {
            CompoundTag componentTag = component.serialize();
            componentTag.putString("type", component.typeId());
            listTag.add(componentTag);
        }
        tag.put("filters", listTag);
        ItemStackData.write(this.stack, tag);
        return this.stack;
    }

    public ItemStack setCraftingInputs(List<WildcardCraftingCell> cells) {
        WildcardPatternPreviewHelper.invalidateCachedPreview(this.stack);
        CompoundTag tag = ItemStackData.read(this.stack);
        tag.putInt("schema_version", SCHEMA_VERSION);
        ListTag listTag = new ListTag();
        for (int i = 0; i < 9; i++) {
            WildcardCraftingCell cell = i < cells.size() ? cells.get(i) : WildcardCraftingCell.empty();
            listTag.add(cell.serialize());
        }
        tag.put(CRAFTING_INPUTS_KEY, listTag);
        ItemStackData.write(this.stack, tag);
        return this.stack;
    }

    public ItemStack setCraftingOutput(WildcardCraftingCell cell) {
        WildcardPatternPreviewHelper.invalidateCachedPreview(this.stack);
        CompoundTag tag = ItemStackData.read(this.stack);
        tag.putInt("schema_version", SCHEMA_VERSION);
        tag.put(CRAFTING_OUTPUT_KEY, (cell == null ? WildcardCraftingCell.empty() : cell).serialize());
        ItemStackData.write(this.stack, tag);
        return this.stack;
    }

    public ItemStack setCanSubstituteItems(boolean canSubstituteItems) {
        WildcardPatternPreviewHelper.invalidateCachedPreview(this.stack);
        CompoundTag tag = ItemStackData.read(this.stack);
        tag.putInt("schema_version", SCHEMA_VERSION);
        tag.putBoolean(CRAFTING_SUBSTITUTE_ITEMS_KEY, canSubstituteItems);
        ItemStackData.write(this.stack, tag);
        return this.stack;
    }

    public ItemStack setCanSubstituteFluids(boolean canSubstituteFluids) {
        WildcardPatternPreviewHelper.invalidateCachedPreview(this.stack);
        CompoundTag tag = ItemStackData.read(this.stack);
        tag.putInt("schema_version", SCHEMA_VERSION);
        tag.putBoolean(CRAFTING_SUBSTITUTE_FLUIDS_KEY, canSubstituteFluids);
        ItemStackData.write(this.stack, tag);
        return this.stack;
    }

    public ItemStack refreshExpansionCache() {
        WildcardPatternPreviewHelper.invalidateCachedPreview(this.stack);
        CompoundTag tag = ItemStackData.read(this.stack);
        tag.remove(CACHED_MATERIALS_KEY);
        if (getMode() == WildcardPatternMode.CRAFTING) {
            ItemStackData.write(this.stack, tag);
            return this.stack;
        }
        if (!usesMaterialExpansion()) {
            ItemStackData.write(this.stack, tag);
            return this.stack;
        }

        ListTag cachedMaterials = new ListTag();
        for (var material : GTCEuAPI.materialManager) {
            if (!test(material)) {
                continue;
            }

            GenericStack[] inputs = getStacks(true, material);
            GenericStack[] outputs = getStacks(false, material);
            if (inputs == null || outputs == null || inputs.length == 0 || outputs.length == 0) {
                continue;
            }

            var key = GTCEuAPI.materialManager.getKey(material);
            if (key != null) {
                cachedMaterials.add(StringTag.valueOf(key.toString()));
            }
        }
        tag.put(CACHED_MATERIALS_KEY, cachedMaterials);
        ItemStackData.write(this.stack, tag);
        return this.stack;
    }

    public boolean test(Material material) {
        if (!usesMaterialExpansion()) {
            return true;
        }
        for (WildcardFilterComponent filter : getFilters()) {
            if (!filter.test(material)) {
                return false;
            }
        }
        return true;
    }

    @Nullable
    public GenericStack[] getStacks(boolean input, Material material) {
        List<WildcardIoComponent> components = input ? getInputs() : getOutputs();
        if (components.isEmpty()) {
            return null;
        }

        var stacks = new ArrayList<GenericStack>(components.size());
        for (WildcardIoComponent component : components) {
            GenericStack stack = component.apply(material);
            if (stack == null) {
                return null;
            }
            stacks.add(stack);
        }
        return stacks.toArray(GenericStack[]::new);
    }

    public Stream<IPatternDetails> generateAllPatterns(Level level) {
        return generateAllPatterns(level, true);
    }

    public Stream<IPatternDetails> generateAllPatterns(Level level, boolean applyRecipeBlacklist) {
        List<IPatternDetails> patterns;
        if (getMode() == WildcardPatternMode.CRAFTING) {
            patterns = generateCraftingPatterns(level);
        } else if (usesRecipeExpansion()) {
            patterns = broadenedae$universalpattern$generateRecipePatterns(level);
        } else if (!usesMaterialExpansion()) {
            patterns = Stream.of(broadenedae$universalpattern$generatePattern(GTMaterials.NULL, level))
                    .filter(Objects::nonNull)
                    .toList();
        } else {
            patterns = broadenedae$universalpattern$getExpandedMaterials().stream()
                    .filter(this::test)
                    .map(material -> broadenedae$universalpattern$generatePattern(material, level))
                    .filter(Objects::nonNull)
                    .toList();
        }

        return (applyRecipeBlacklist
                ? WildcardRecipeBlacklistSupport.filter(patterns, getRecipeBlacklist())
                : List.copyOf(patterns)).stream();
    }

    public List<Material> materialExpansionCandidates() {
        return broadenedae$universalpattern$getExpandedMaterials();
    }

    public Iterator<Material> materialExpansionCandidateIterator() {
        return broadenedae$universalpattern$expandedMaterialIterator();
    }

    public List<RecipeHolder<?>> recipeExpansionCandidates(Level level) {
        if (level == null) {
            return List.of();
        }
        return List.copyOf(level.getRecipeManager().getRecipes());
    }

    public Iterator<RecipeHolder<?>> recipeExpansionCandidateIterator(Level level) {
        if (level == null) {
            return Collections.emptyIterator();
        }
        return level.getRecipeManager().getRecipes().iterator();
    }

    public List<RecipeHolder<CraftingRecipe>> craftingRecipeCandidates(Level level) {
        if (level == null) {
            return List.of();
        }
        return List.copyOf(level.getRecipeManager().getAllRecipesFor(RecipeType.CRAFTING));
    }

    public Iterator<RecipeHolder<CraftingRecipe>> craftingRecipeCandidateIterator(Level level) {
        if (level == null) {
            return Collections.emptyIterator();
        }
        return level.getRecipeManager().getAllRecipesFor(RecipeType.CRAFTING).iterator();
    }

    public boolean canUseExactCraftingLookup() {
        return broadenedae$universalpattern$canUseExactCraftingLookup(getCraftingInputs());
    }

    public List<IPatternDetails> generateExactCraftingPatterns(Level level) {
        WildcardCraftingCell outputCell = getCraftingOutput();
        if (outputCell.isEmpty()) {
            return List.of();
        }
        List<IPatternDetails> patterns = broadenedae$universalpattern$generateExactCraftingPatterns(level, outputCell);
        return patterns == null ? List.of() : patterns;
    }

    public List<IPatternDetails> generateConfiguredCraftingPatterns(Level level) {
        WildcardCraftingCell outputCell = getCraftingOutput();
        if (outputCell.isEmpty()) {
            return List.of();
        }
        List<IPatternDetails> patterns = broadenedae$universalpattern$generateConfiguredCraftingPatterns(level,
                outputCell);
        return patterns == null ? List.of() : patterns;
    }

    @Nullable
    public IPatternDetails generateCraftingPatternCandidate(RecipeHolder<CraftingRecipe> recipe, Level level) {
        return broadenedae$universalpattern$generateCraftingPattern(recipe, level);
    }

    @Nullable
    public IPatternDetails generateMaterialPatternCandidate(Material material, Level level) {
        return broadenedae$universalpattern$generatePattern(material, level);
    }

    public List<IPatternDetails> generateRecipePatternCandidates(RecipeHolder<?> recipe, Level level) {
        return broadenedae$universalpattern$generateRecipePatterns(recipe, level);
    }

    public String patternIdentity(IPatternDetails details) {
        return broadenedae$universalpattern$patternIdentity(details);
    }

    @Nullable
    public IPatternDetails generateRepresentativePattern(Level level) {
        return generateAllPatterns(level).findFirst().orElse(null);
    }

    public static Stream<IPatternDetails> decodePatterns(ItemStack stack, Level level) {
        return decodePatterns(stack, level, true);
    }

    public static Stream<IPatternDetails> decodePatterns(ItemStack stack, Level level, boolean applyRecipeBlacklist) {
        return WildcardPatternLogic.on(stack).generateAllPatterns(level, applyRecipeBlacklist);
    }

    @Nullable
    public static IPatternDetails decodeRepresentativePattern(ItemStack stack, Level level) {
        return WildcardPatternLogic.on(stack).generateRepresentativePattern(level);
    }

    private List<IPatternDetails> generateCraftingPatterns(Level level) {
        WildcardCraftingCell outputCell = getCraftingOutput();
        if (outputCell.isEmpty()) {
            return List.of();
        }

        List<IPatternDetails> exactPatterns = broadenedae$universalpattern$generateExactCraftingPatterns(level,
                outputCell);
        if (exactPatterns != null) {
            return exactPatterns;
        }

        var recipes = level.getRecipeManager().getAllRecipesFor(RecipeType.CRAFTING);
        var patterns = new ArrayList<IPatternDetails>(recipes.size());
        Set<String> identities = new LinkedHashSet<>();
        for (RecipeHolder<CraftingRecipe> recipe : recipes) {
            var details = broadenedae$universalpattern$generateCraftingPattern(recipe, level);
            if (details == null) {
                continue;
            }
            String identity = broadenedae$universalpattern$patternIdentity(details);
            if (identities.add(identity)) {
                patterns.add(details);
            }
        }
        return patterns;
    }

    private @Nullable List<IPatternDetails> broadenedae$universalpattern$generateExactCraftingPatterns(Level level,
            WildcardCraftingCell outputCell) {
        List<WildcardCraftingCell> inputCells = getCraftingInputs();
        if (!broadenedae$universalpattern$canUseExactCraftingLookup(inputCells)) {
            return null;
        }

        return broadenedae$universalpattern$generateConfiguredCraftingPatterns(level, outputCell);
    }

    private @Nullable List<IPatternDetails> broadenedae$universalpattern$generateConfiguredCraftingPatterns(Level level,
            WildcardCraftingCell outputCell) {
        if (level == null) {
            return List.of();
        }

        List<WildcardCraftingCell> inputCells = getCraftingInputs();
        ItemStack[] craftingGrid = broadenedae$universalpattern$createConfiguredCraftingGrid(inputCells);
        var container = broadenedae$universalpattern$createCraftingInput(craftingGrid);
        var recipes = level.getRecipeManager().getRecipesFor(RecipeType.CRAFTING, container, level);
        if (recipes.isEmpty()) {
            return List.of();
        }

        var patterns = new ArrayList<IPatternDetails>(recipes.size());
        Set<String> identities = new LinkedHashSet<>();
        for (RecipeHolder<CraftingRecipe> holder : recipes) {
            CraftingRecipe recipe = holder.value();
            ItemStack actualOutput = recipe.assemble(container, level.registryAccess());
            if (actualOutput.isEmpty() || !broadenedae$universalpattern$matchesCraftingOutput(outputCell, actualOutput)) {
                continue;
            }

            ItemStack encodedPattern = PatternDetailsHelper.encodeCraftingPattern(holder,
                    broadenedae$universalpattern$copyCraftingGrid(craftingGrid), actualOutput.copy(),
                    canSubstituteItems(), canSubstituteFluids());
            IPatternDetails details = PatternDetailsHelper.decodePattern(encodedPattern, level);
            if (details == null) {
                continue;
            }

            String identity = broadenedae$universalpattern$patternIdentity(details);
            if (identities.add(identity)) {
                patterns.add(details);
            }
        }
        return patterns;
    }

    @Nullable
    private IPatternDetails broadenedae$universalpattern$generateCraftingPattern(RecipeHolder<CraftingRecipe> holder,
            Level level) {
        CraftingRecipe recipe = holder.value();
        var inputCells = getCraftingInputs();
        var outputCell = getCraftingOutput();
        ItemStack resultItem = recipe.getResultItem(level.registryAccess());
        if (resultItem.isEmpty() || !broadenedae$universalpattern$matchesCraftingOutput(outputCell, resultItem)) {
            return null;
        }

        ItemStack[] craftingGrid = recipe instanceof ShapedRecipe shapedRecipe
                ? broadenedae$universalpattern$resolveShapedCraftingInputs(shapedRecipe, inputCells)
                : broadenedae$universalpattern$resolveShapelessCraftingInputs(recipe, inputCells);
        if (craftingGrid == null) {
            return null;
        }

        var container = broadenedae$universalpattern$createCraftingInput(craftingGrid);
        if (!recipe.matches(container, level)) {
            return null;
        }

        ItemStack actualOutput = recipe.assemble(container, level.registryAccess());
        if (actualOutput.isEmpty() || !broadenedae$universalpattern$matchesCraftingOutput(outputCell, actualOutput)) {
            return null;
        }

        ItemStack encodedPattern = PatternDetailsHelper.encodeCraftingPattern(holder, craftingGrid, actualOutput.copy(),
                canSubstituteItems(), canSubstituteFluids());
        return PatternDetailsHelper.decodePattern(encodedPattern, level);
    }

    private static boolean broadenedae$universalpattern$canUseExactCraftingLookup(
            List<WildcardCraftingCell> configuredInputs) {
        for (WildcardCraftingCell cell : configuredInputs) {
            if (cell != null && !cell.isEmpty() && cell.tagMode()) {
                return false;
            }
        }
        return true;
    }

    private static ItemStack[] broadenedae$universalpattern$createConfiguredCraftingGrid(
            List<WildcardCraftingCell> configuredInputs) {
        ItemStack[] craftingGrid = broadenedae$universalpattern$emptyCraftingGrid();
        for (int i = 0; i < Math.min(9, configuredInputs.size()); i++) {
            WildcardCraftingCell cell = configuredInputs.get(i);
            if (cell == null || cell.isEmpty()) {
                continue;
            }
            craftingGrid[i] = cell.sample().copyWithCount(1);
        }
        return craftingGrid;
    }

    private static ItemStack[] broadenedae$universalpattern$copyCraftingGrid(ItemStack[] craftingGrid) {
        ItemStack[] copied = new ItemStack[craftingGrid.length];
        for (int i = 0; i < craftingGrid.length; i++) {
            ItemStack stack = craftingGrid[i];
            copied[i] = stack == null || stack.isEmpty() ? ItemStack.EMPTY : stack.copy();
        }
        return copied;
    }

    private ItemStack[] broadenedae$universalpattern$resolveShapedCraftingInputs(ShapedRecipe recipe,
            List<WildcardCraftingCell> configuredInputs) {
        ItemStack[] craftingGrid = broadenedae$universalpattern$emptyCraftingGrid();
        int width = recipe.getWidth();
        int height = recipe.getHeight();
        List<Ingredient> ingredients = recipe.getIngredients();

        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 3; col++) {
                int index = row * 3 + col;
                Ingredient ingredient = Ingredient.EMPTY;
                if (row < height && col < width) {
                    int ingredientIndex = row * width + col;
                    if (ingredientIndex < ingredients.size()) {
                        ingredient = ingredients.get(ingredientIndex);
                    }
                }

                WildcardCraftingCell cell = configuredInputs.get(index);
                if (ingredient == null || ingredient.isEmpty()) {
                    if (!cell.isEmpty()) {
                        return null;
                    }
                    continue;
                }

                ItemStack representative = broadenedae$universalpattern$pickRepresentative(cell, ingredient.getItems());
                if (representative.isEmpty()) {
                    return null;
                }
                craftingGrid[index] = representative;
            }
        }

        return craftingGrid;
    }

    private ItemStack[] broadenedae$universalpattern$resolveShapelessCraftingInputs(CraftingRecipe recipe,
            List<WildcardCraftingCell> configuredInputs) {
        List<Ingredient> ingredients = recipe.getIngredients().stream()
                .filter(ingredient -> ingredient != null && !ingredient.isEmpty())
                .toList();
        List<Integer> configuredIndexes = new ArrayList<>();
        for (int i = 0; i < configuredInputs.size(); i++) {
            if (!configuredInputs.get(i).isEmpty()) {
                configuredIndexes.add(i);
            }
        }

        if (ingredients.isEmpty() || configuredIndexes.size() != ingredients.size()) {
            return null;
        }

        ItemStack[] craftingGrid = broadenedae$universalpattern$emptyCraftingGrid();
        if (!broadenedae$universalpattern$assignShapelessInputs(configuredInputs, configuredIndexes, ingredients, 0,
                new boolean[ingredients.size()], craftingGrid)) {
            return null;
        }
        return craftingGrid;
    }

    private boolean broadenedae$universalpattern$assignShapelessInputs(List<WildcardCraftingCell> configuredInputs,
            List<Integer> configuredIndexes, List<Ingredient> ingredients, int depth, boolean[] usedIngredients,
            ItemStack[] craftingGrid) {
        if (depth >= configuredIndexes.size()) {
            return true;
        }

        int gridIndex = configuredIndexes.get(depth);
        WildcardCraftingCell cell = configuredInputs.get(gridIndex);
        for (int ingredientIndex = 0; ingredientIndex < ingredients.size(); ingredientIndex++) {
            if (usedIngredients[ingredientIndex]) {
                continue;
            }

            ItemStack representative = broadenedae$universalpattern$pickRepresentative(cell,
                    ingredients.get(ingredientIndex).getItems());
            if (representative.isEmpty()) {
                continue;
            }

            usedIngredients[ingredientIndex] = true;
            craftingGrid[gridIndex] = representative;
            if (broadenedae$universalpattern$assignShapelessInputs(configuredInputs, configuredIndexes, ingredients,
                    depth + 1, usedIngredients, craftingGrid)) {
                return true;
            }
            craftingGrid[gridIndex] = ItemStack.EMPTY;
            usedIngredients[ingredientIndex] = false;
        }

        return false;
    }

    private boolean broadenedae$universalpattern$matchesCraftingOutput(WildcardCraftingCell outputCell, ItemStack result) {
        if (outputCell == null || outputCell.isEmpty() || result.isEmpty()) {
            return false;
        }
        if (outputCell.tagMode()) {
            return outputCell.tag().matchesRecipeItem(result);
        }
        ItemStack sample = outputCell.sample();
        return !sample.isEmpty()
                && result.is(sample.getItem());
    }

    private ItemStack broadenedae$universalpattern$pickRepresentative(WildcardCraftingCell cell, ItemStack[] candidates) {
        if (cell == null || cell.isEmpty() || candidates == null || candidates.length == 0) {
            return ItemStack.EMPTY;
        }

        if (cell.tagMode()) {
            return cell.tag().pickRecipeRepresentative(candidates);
        }

        ItemStack sample = cell.sample();
        for (ItemStack candidate : candidates) {
            if (candidate != null && !candidate.isEmpty() && candidate.is(sample.getItem())) {
                return candidate.copyWithCount(1);
            }
        }
        return ItemStack.EMPTY;
    }

    private static ItemStack[] broadenedae$universalpattern$emptyCraftingGrid() {
        ItemStack[] grid = new ItemStack[9];
        Arrays.fill(grid, ItemStack.EMPTY);
        return grid;
    }

    private static CraftingInput broadenedae$universalpattern$createCraftingInput(ItemStack[] grid) {
        var items = new ArrayList<ItemStack>(9);
        for (int i = 0; i < 9; i++) {
            ItemStack stack = i < grid.length ? grid[i] : null;
            items.add(stack == null ? ItemStack.EMPTY : stack.copy());
        }
        return CraftingInput.of(3, 3, items);
    }

    private IPatternDetails broadenedae$universalpattern$generatePattern(Material material, Level level) {
        GenericStack[] inputs = getStacks(true, material);
        GenericStack[] outputs = getStacks(false, material);
        if (inputs == null || outputs == null || inputs.length == 0 || outputs.length == 0) {
            return null;
        }

        ItemStack encodedPattern = PatternDetailsHelper.encodeProcessingPattern(Arrays.asList(inputs),
                Arrays.asList(outputs));
        return PatternDetailsHelper.decodePattern(encodedPattern, level);
    }

    private List<Material> broadenedae$universalpattern$getExpandedMaterials() {
        CompoundTag tag = ItemStackData.readOrNull(this.stack);
        if (tag != null && tag.contains(CACHED_MATERIALS_KEY, Tag.TAG_LIST)) {
            ListTag cached = tag.getList(CACHED_MATERIALS_KEY, Tag.TAG_STRING);
            if (!cached.isEmpty()) {
                var resolved = new ArrayList<Material>(cached.size());
                for (Tag entry : cached) {
                    if (entry instanceof net.minecraft.nbt.StringTag stringTag) {
                        Material material = broadenedae$universalpattern$resolveCachedMaterial(stringTag.getAsString());
                        if (material != null) {
                            resolved.add(material);
                        }
                    }
                }
                if (!resolved.isEmpty()) {
                    return resolved;
                }
            }
        }

        var registered = new ArrayList<Material>();
        GTCEuAPI.materialManager.forEach(registered::add);
        return registered;
    }

    private Iterator<Material> broadenedae$universalpattern$expandedMaterialIterator() {
        CompoundTag tag = ItemStackData.readOrNull(this.stack);
        if (tag != null && tag.contains(CACHED_MATERIALS_KEY, Tag.TAG_LIST)) {
            ListTag cached = tag.getList(CACHED_MATERIALS_KEY, Tag.TAG_STRING);
            if (!cached.isEmpty()) {
                return new Iterator<>() {
                    private final Iterator<Tag> entries = cached.iterator();
                    private Material next = advance();

                    @Override
                    public boolean hasNext() {
                        return this.next != null;
                    }

                    @Override
                    public Material next() {
                        Material current = this.next;
                        if (current == null) {
                            throw new java.util.NoSuchElementException();
                        }
                        this.next = advance();
                        return current;
                    }

                    private Material advance() {
                        while (this.entries.hasNext()) {
                            Tag entry = this.entries.next();
                            if (entry instanceof net.minecraft.nbt.StringTag stringTag) {
                                Material material = broadenedae$universalpattern$resolveCachedMaterial(
                                        stringTag.getAsString());
                                if (material != null) {
                                    return material;
                                }
                            }
                        }
                        return null;
                    }
                };
            }
        }

        return GTCEuAPI.materialManager.iterator();
    }

    private static @Nullable Material broadenedae$universalpattern$resolveCachedMaterial(String key) {
        var cache = materialLookupCache;
        if (cache == null) {
            synchronized (WildcardPatternLogic.class) {
                cache = materialLookupCache;
                if (cache == null) {
                    var rebuilt = new LinkedHashMap<String, Material>();
                    for (var material : GTCEuAPI.materialManager) {
                        var materialKey = GTCEuAPI.materialManager.getKey(material);
                        if (materialKey != null) {
                            rebuilt.put(materialKey.toString(), material);
                        }
                    }
                    materialLookupCache = rebuilt;
                    cache = rebuilt;
                }
            }
        }
        return cache.get(key);
    }

    private List<WildcardIoComponent> readIoList(String key) {
        CompoundTag tag = ItemStackData.read(this.stack);
        ListTag listTag = tag.getList(key, Tag.TAG_COMPOUND);
        var components = new ArrayList<WildcardIoComponent>(listTag.size());
        for (Tag entry : listTag) {
            if (entry instanceof CompoundTag compoundTag) {
                WildcardIoComponent component = readIo(compoundTag);
                if (component != null) {
                    components.add(component);
                }
            }
        }
        return components;
    }

    private void writeIoList(String key, List<WildcardIoComponent> components) {
        CompoundTag tag = ItemStackData.read(this.stack);
        tag.putInt("schema_version", SCHEMA_VERSION);
        ListTag listTag = new ListTag();
        for (WildcardIoComponent component : components) {
            CompoundTag componentTag = component.serialize();
            componentTag.putString("type", component.typeId());
            listTag.add(componentTag);
        }
        tag.put(key, listTag);
        ItemStackData.write(this.stack, tag);
    }

    public boolean usesMaterialExpansion() {
        if (getMode() == WildcardPatternMode.CRAFTING) {
            return false;
        }
        return getInputs().stream().anyMatch(WildcardIoComponent::dependsOnMaterial)
                || getOutputs().stream().anyMatch(WildcardIoComponent::dependsOnMaterial);
    }

    public boolean usesRecipeExpansion() {
        if (getMode() == WildcardPatternMode.CRAFTING) {
            return false;
        }
        return getInputs().stream().anyMatch(WildcardIoComponent::dependsOnRecipe)
                || getOutputs().stream().anyMatch(WildcardIoComponent::dependsOnRecipe);
    }

    private List<IPatternDetails> broadenedae$universalpattern$generateRecipePatterns(Level level) {
        var patterns = new ArrayList<IPatternDetails>();
        Set<String> identities = new HashSet<>();
        for (RecipeHolder<?> recipe : level.getRecipeManager().getRecipes()) {
            for (IPatternDetails details : broadenedae$universalpattern$generateRecipePatterns(recipe, level)) {
                String identity = broadenedae$universalpattern$patternIdentity(details);
                if (identities.add(identity)) {
                    patterns.add(details);
                }
            }
        }
        return patterns;
    }

    private List<IPatternDetails> broadenedae$universalpattern$generateRecipePatterns(RecipeHolder<?> holder,
            Level level) {
        Recipe<?> recipe = holder.value();
        List<WildcardIoComponent> inputComponents = getInputs();
        List<WildcardIoComponent> outputComponents = getOutputs();
        if (inputComponents.isEmpty() || outputComponents.size() != 1) {
            return List.of();
        }

        List<Ingredient> ingredients = recipe.getIngredients().stream()
                .filter(ingredient -> ingredient != null && !ingredient.isEmpty())
                .toList();
        if (ingredients.isEmpty()) {
            return List.of();
        }

        int requiredSlots = 0;
        for (WildcardIoComponent component : inputComponents) {
            if (!broadenedae$universalpattern$supportsRecipeInput(component)) {
                return List.of();
            }
            requiredSlots += broadenedae$universalpattern$recipeInputSlotDemand(component);
        }
        if (requiredSlots != ingredients.size()) {
            return List.of();
        }

        ItemStack resultItem = recipe.getResultItem(level.registryAccess());
        if (resultItem.isEmpty()) {
            return List.of();
        }
        if (!broadenedae$universalpattern$matchesOutput(outputComponents.get(0), resultItem)) {
            return List.of();
        }

        var matchedInputs = new ArrayList<ItemStack[]>();
        broadenedae$universalpattern$collectRecipeInputAssignments(inputComponents, ingredients, 0,
                new boolean[ingredients.size()], new ItemStack[inputComponents.size()], matchedInputs);
        if (matchedInputs.isEmpty()) {
            return List.of();
        }

        var patterns = new ArrayList<IPatternDetails>(matchedInputs.size());
        for (ItemStack[] matched : matchedInputs) {
            GenericStack[] sparseInputs = new GenericStack[matched.length];
            for (int i = 0; i < matched.length; i++) {
                ItemStack stack = matched[i].copy();
                stack.setCount((int) Math.min(Integer.MAX_VALUE,
                        Math.max(1L, broadenedae$universalpattern$componentAmount(inputComponents.get(i)))));
                sparseInputs[i] = GenericStack.fromItemStack(stack);
            }

            ItemStack concreteOutput = resultItem.copy();
            long outputAmount = (long) concreteOutput.getCount()
                    * Math.max(1L, broadenedae$universalpattern$componentAmount(outputComponents.get(0)));
            concreteOutput.setCount((int) Math.min(Integer.MAX_VALUE, outputAmount));
            GenericStack[] sparseOutputs = new GenericStack[] { GenericStack.fromItemStack(concreteOutput) };

            ItemStack encodedPattern = PatternDetailsHelper.encodeProcessingPattern(Arrays.asList(sparseInputs),
                    Arrays.asList(sparseOutputs));
            IPatternDetails details = PatternDetailsHelper.decodePattern(encodedPattern, level);
            if (details != null) {
                patterns.add(details);
            }
        }
        return patterns;
    }

    private void broadenedae$universalpattern$collectRecipeInputAssignments(List<WildcardIoComponent> inputComponents,
            List<Ingredient> ingredients, int componentIndex, boolean[] usedSlots, ItemStack[] matchedInputs,
            List<ItemStack[]> matches) {
        if (componentIndex >= inputComponents.size()) {
            matches.add(matchedInputs.clone());
            return;
        }

        WildcardIoComponent component = inputComponents.get(componentIndex);
        int slotsNeeded = broadenedae$universalpattern$recipeInputSlotDemand(component);
        for (ItemStack representative : broadenedae$universalpattern$candidateRepresentatives(component, ingredients)) {
            if (representative.isEmpty()) {
                continue;
            }
            broadenedae$universalpattern$assignRepresentativeSlots(inputComponents, ingredients, componentIndex, component,
                    representative, slotsNeeded, 0, usedSlots, matchedInputs, matches);
        }
    }

    private void broadenedae$universalpattern$assignRepresentativeSlots(List<WildcardIoComponent> inputComponents,
            List<Ingredient> ingredients, int componentIndex, WildcardIoComponent component, ItemStack representative,
            int slotsNeeded, int slotsAssigned, boolean[] usedSlots, ItemStack[] matchedInputs,
            List<ItemStack[]> matches) {
        if (slotsAssigned >= slotsNeeded) {
            matchedInputs[componentIndex] = representative.copyWithCount(1);
            broadenedae$universalpattern$collectRecipeInputAssignments(inputComponents, ingredients, componentIndex + 1,
                    usedSlots, matchedInputs, matches);
            matchedInputs[componentIndex] = ItemStack.EMPTY;
            return;
        }

        for (int i = 0; i < ingredients.size(); i++) {
            if (usedSlots[i]) {
                continue;
            }
            if (!broadenedae$universalpattern$ingredientAcceptsRepresentative(component, representative, ingredients.get(i))) {
                continue;
            }

            usedSlots[i] = true;
            broadenedae$universalpattern$assignRepresentativeSlots(inputComponents, ingredients, componentIndex, component,
                    representative, slotsNeeded, slotsAssigned + 1, usedSlots, matchedInputs, matches);
            usedSlots[i] = false;
        }
    }

    private List<ItemStack> broadenedae$universalpattern$candidateRepresentatives(WildcardIoComponent component,
            List<Ingredient> ingredients) {
        var representatives = new ArrayList<ItemStack>();
        Set<String> identities = new HashSet<>();

        if (component instanceof AutoDirectIoComponent direct) {
            ItemStack template = direct.template();
            if (!template.isEmpty()) {
                String id = broadenedae$universalpattern$itemIdentity(template);
                if (identities.add(id)) {
                    representatives.add(template.copyWithCount(1));
                }
            }
            return representatives;
        }

        if (component instanceof DirectItemIoComponent direct) {
            ItemStack template = direct.template();
            if (!template.isEmpty()) {
                String id = broadenedae$universalpattern$itemIdentity(template);
                if (identities.add(id)) {
                    representatives.add(template.copyWithCount(1));
                }
            }
            return representatives;
        }

        for (Ingredient ingredient : ingredients) {
            if (ingredient == null || ingredient.isEmpty()) {
                continue;
            }
            for (ItemStack candidate : ingredient.getItems()) {
                if (candidate == null || candidate.isEmpty()) {
                    continue;
                }
                if (!broadenedae$universalpattern$componentMatchesItem(component, candidate)) {
                    continue;
                }
                String id = broadenedae$universalpattern$itemIdentity(candidate);
                if (identities.add(id)) {
                    representatives.add(candidate.copyWithCount(1));
                }
            }
        }
        return representatives;
    }

    private boolean broadenedae$universalpattern$ingredientAcceptsRepresentative(WildcardIoComponent component,
            ItemStack representative, Ingredient ingredient) {
        if (representative.isEmpty() || ingredient == null || ingredient.isEmpty()) {
            return false;
        }

        if (!broadenedae$universalpattern$componentMatchesItem(component, representative)) {
            return false;
        }

        return ingredient.test(representative);
    }

    private boolean broadenedae$universalpattern$componentMatchesItem(WildcardIoComponent component, ItemStack candidate) {
        if (candidate == null || candidate.isEmpty()) {
            return false;
        }

        if (component instanceof AutoDirectIoComponent direct) {
            ItemStack template = direct.template();
            return !template.isEmpty() && candidate.is(template.getItem());
        }

        if (component instanceof DirectItemIoComponent direct) {
            ItemStack template = direct.template();
            return !template.isEmpty() && candidate.is(template.getItem());
        }

        if (component instanceof GtItemPrefixIoComponent gtPrefix) {
            var prefix = com.gregtechceu.gtceu.api.material.ChemicalHelper.getPrefix(candidate.getItem());
            return prefix != null && prefix == gtPrefix.prefix();
        }

        if (component instanceof AutoTagIoComponent autoTag) {
            return autoTag.tag().matchesRecipeItem(candidate);
        }

        return false;
    }

    private int broadenedae$universalpattern$recipeInputSlotDemand(WildcardIoComponent component) {
        return (int) Math.min(Integer.MAX_VALUE, Math.max(1L, broadenedae$universalpattern$componentAmount(component)));
    }

    private boolean broadenedae$universalpattern$supportsRecipeInput(WildcardIoComponent component) {
        return component instanceof AutoDirectIoComponent
                || component instanceof AutoTagIoComponent
                || component instanceof DirectItemIoComponent
                || component instanceof GtItemPrefixIoComponent;
    }

    private String broadenedae$universalpattern$itemIdentity(ItemStack stack) {
        StringBuilder builder = new StringBuilder();
        builder.append(net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem()));
        var tag = ItemStackData.readOrNull(stack);
        if (tag != null) {
            builder.append('#').append(tag.hashCode());
        }
        return builder.toString();
    }

    private boolean broadenedae$universalpattern$matchesOutput(WildcardIoComponent component, ItemStack resultItem) {
        if (resultItem.isEmpty()) {
            return false;
        }

        if (component instanceof AutoDirectIoComponent direct) {
            ItemStack template = direct.template();
            return !template.isEmpty() && resultItem.is(template.getItem());
        }

        if (component instanceof DirectItemIoComponent direct) {
            ItemStack template = direct.template();
            return !template.isEmpty() && resultItem.is(template.getItem());
        }

        if (component instanceof GtItemPrefixIoComponent gtPrefix) {
            var prefix = com.gregtechceu.gtceu.api.material.ChemicalHelper.getPrefix(resultItem.getItem());
            return prefix != null && prefix == gtPrefix.prefix();
        }

        if (component instanceof AutoTagIoComponent autoTag) {
            return autoTag.tag().matchesRecipeItem(resultItem);
        }

        return false;
    }

    private long broadenedae$universalpattern$componentAmount(WildcardIoComponent component) {
        if (component instanceof AutoDirectIoComponent direct) {
            return direct.amount();
        }
        if (component instanceof AutoTagIoComponent autoTag) {
            return autoTag.amount();
        }
        if (component instanceof DirectItemIoComponent direct) {
            return direct.amount();
        }
        if (component instanceof GtItemPrefixIoComponent gtPrefix) {
            return gtPrefix.amount();
        }
        return 1L;
    }

    private String broadenedae$universalpattern$patternIdentity(IPatternDetails details) {
        StringBuilder builder = new StringBuilder();
        for (var input : details.getInputs()) {
            GenericStack stack = input.getPossibleInputs().length == 0 ? null : input.getPossibleInputs()[0];
            builder.append(stack == null || stack.what() == null ? "null" : stack.what()).append('@')
                    .append(stack == null ? 0 : stack.amount() * input.getMultiplier()).append(';');
        }
        builder.append("->");
        for (var output : details.getOutputs()) {
            builder.append(output == null || output.what() == null ? "null" : output.what()).append('@')
                    .append(output == null ? 0 : output.amount()).append(';');
        }
        return builder.toString();
    }

    @Nullable
    private static WildcardIoComponent readIo(CompoundTag tag) {
        return switch (tag.getString("type")) {
            case "direct_io" -> AutoDirectIoComponent.deserialize(tag);
            case "tag_io" -> AutoTagIoComponent.deserialize(tag);
            case "direct_item" -> DirectItemIoComponent.deserialize(tag);
            case "direct_fluid" -> DirectFluidIoComponent.deserialize(tag);
            case "gt_item_prefix" -> GtItemPrefixIoComponent.deserialize(tag);
            case "gt_fluid_key" -> GtFluidKeyIoComponent.deserialize(tag);
            default -> null;
        };
    }

    @Nullable
    private static WildcardFilterComponent readFilter(CompoundTag tag) {
        return switch (tag.getString("type")) {
            case "material" -> MaterialFilterComponent.deserialize(tag);
            case "flag" -> FlagFilterComponent.deserialize(tag);
            case "property" -> PropertyFilterComponent.deserialize(tag);
            default -> null;
        };
    }
}
