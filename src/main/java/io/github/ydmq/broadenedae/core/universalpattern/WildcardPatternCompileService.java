package io.github.ydmq.broadenedae.core.universalpattern;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.Set;
import java.util.WeakHashMap;

import appeng.api.crafting.IPatternDetails;
import com.gregtechceu.gtceu.api.data.chemical.material.Material;
import com.gregtechceu.gtceu.common.data.GTMaterials;
import io.github.ydmq.broadenedae.BroadenedAeMod;
import io.github.ydmq.broadenedae.core.universalpattern.reborn.WildcardPatternLogic;
import io.github.ydmq.broadenedae.core.universalpattern.reborn.WildcardPatternMode;
import io.github.ydmq.broadenedae.core.universalpattern.reborn.WildcardRecipeBlacklistSupport;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.level.Level;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;

public final class WildcardPatternCompileService {
    private static final long BUDGET_NANOS = 1_500_000L;
    private static final int CACHE_LIMIT = 512;
    private static final int MAX_CANDIDATES_PER_TICK = 1;
    private static final int MAX_MATERIAL_CANDIDATES_PER_TICK = 128;
    private static final int MAX_LEGALITY_RECIPES_PER_TICK = 8;
    private static final Map<Level, Map<String, CompiledPatterns>> CACHE = Collections.synchronizedMap(new WeakHashMap<>());
    private static final Map<Level, Queue<CompileJob>> QUEUES = Collections.synchronizedMap(new WeakHashMap<>());
    private static final Map<Level, Map<String, CompileJob>> JOBS = Collections.synchronizedMap(new WeakHashMap<>());

    private WildcardPatternCompileService() {
    }

    public static CompiledPatterns getCached(Level level, ItemStack stack, boolean keepByProduct, boolean fullOutputs,
            String scope) {
        if (level == null || stack == null || stack.isEmpty() || !UniversalPatternSupport.isWildcardPattern(stack)) {
            return CompiledPatterns.empty();
        }

        CompiledPatterns cached = getCached(level, key(stack, keepByProduct, fullOutputs, scope));
        return cached == null ? null : cached.copyFor(level);
    }

    public static CompiledPatterns getOrQueue(Level level, ItemStack stack, boolean keepByProduct, boolean fullOutputs,
            String scope, Object owner, Runnable onCompiled) {
        if (level == null || stack == null || stack.isEmpty() || !UniversalPatternSupport.isWildcardPattern(stack)) {
            return CompiledPatterns.empty();
        }

        String key = key(stack, keepByProduct, fullOutputs, scope);
        CompiledPatterns cached = getCached(level, key);
        if (cached != null) {
            return cached.copyFor(level);
        }

        CompiledPatterns immediate = compileImmediateIfCheap(level, stack, keepByProduct);
        if (immediate != null) {
            putCached(level, key, immediate);
            return immediate.copyFor(level);
        }

        enqueue(level, key, stack.copyWithCount(1), keepByProduct, fullOutputs, scope, onCompiled);
        return null;
    }

    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || event.getServer() == null) {
            return;
        }

        long deadline = System.nanoTime() + BUDGET_NANOS;
        for (ServerLevel level : event.getServer().getAllLevels()) {
            processLevelQueue(level, deadline);
            if (System.nanoTime() >= deadline) {
                return;
            }
        }
    }

    public static void pump(Level level, long budgetNanos) {
        if (level == null || budgetNanos <= 0L) {
            return;
        }
        processLevelQueue(level, System.nanoTime() + budgetNanos);
    }

    private static void processLevelQueue(Level level, long deadline) {
        Queue<CompileJob> queue;
        synchronized (QUEUES) {
            queue = QUEUES.get(level);
        }
        if (queue == null) {
            return;
        }

        int visited = 0;
        while (System.nanoTime() < deadline && visited++ < 16) {
            CompileJob job;
            synchronized (queue) {
                job = queue.poll();
            }
            if (job == null) {
                return;
            }

            if (getCached(level, job.key()) != null) {
                removeJob(level, job.key());
                job.runCallbacks();
                continue;
            }

            long started = System.nanoTime();
            job.process(level, deadline);
            if (job.isComplete()) {
                CompiledPatterns compiled = job.finish(level);
                putCached(level, job.key(), compiled);
                removeJob(level, job.key());
                long elapsedMillis = (System.nanoTime() - job.createdAtNanos()) / 1_000_000L;
                if (elapsedMillis >= 50L) {
                    BroadenedAeMod.LOGGER.debug("Compiled wildcard pattern cache over {} ms for scope {}.",
                            elapsedMillis, job.scope());
                }
                job.runCallbacks();
                continue;
            }

            synchronized (queue) {
                queue.add(job);
            }

            if (System.nanoTime() - started >= BUDGET_NANOS) {
                return;
            }
        }
    }

    private static CompiledPatterns getCached(Level level, String key) {
        Map<String, CompiledPatterns> levelCache;
        synchronized (CACHE) {
            levelCache = CACHE.get(level);
        }
        if (levelCache == null) {
            return null;
        }
        synchronized (levelCache) {
            return levelCache.get(key);
        }
    }

    private static void putCached(Level level, String key, CompiledPatterns patterns) {
        Map<String, CompiledPatterns> levelCache;
        synchronized (CACHE) {
            levelCache = CACHE.computeIfAbsent(level, ignored -> newCache());
        }
        synchronized (levelCache) {
            levelCache.put(key, patterns);
        }
    }

    private static void enqueue(Level level, String key, ItemStack stack, boolean keepByProduct, boolean fullOutputs,
            String scope, Runnable onCompiled) {
        Map<String, CompileJob> levelJobs;
        synchronized (JOBS) {
            levelJobs = JOBS.computeIfAbsent(level, ignored -> new LinkedHashMap<>());
        }

        CompileJob job;
        boolean created = false;
        synchronized (levelJobs) {
            job = levelJobs.get(key);
            if (job == null) {
                job = new CompileJob(key, stack, keepByProduct, fullOutputs, scope);
                levelJobs.put(key, job);
                created = true;
            }
            job.addCallback(onCompiled);
        }

        if (!created) {
            return;
        }

        Queue<CompileJob> queue;
        synchronized (QUEUES) {
            queue = QUEUES.computeIfAbsent(level, ignored -> new ArrayDeque<>());
        }
        synchronized (queue) {
            queue.add(job);
        }
    }

    private static void removeJob(Level level, String key) {
        Map<String, CompileJob> levelJobs;
        synchronized (JOBS) {
            levelJobs = JOBS.get(level);
        }
        if (levelJobs == null) {
            return;
        }
        synchronized (levelJobs) {
            levelJobs.remove(key);
        }
    }

    private static Map<String, CompiledPatterns> newCache() {
        return new LinkedHashMap<>(64, 0.75F, true) {
            @Override
            protected boolean removeEldestEntry(Map.Entry<String, CompiledPatterns> eldest) {
                return size() > CACHE_LIMIT;
            }
        };
    }

    private static String key(ItemStack stack, boolean keepByProduct, boolean fullOutputs, String scope) {
        return WildcardPatternLogic.cacheIdentity(stack)
                + "|keepByProduct=" + keepByProduct
                + "|fullOutputs=" + fullOutputs
                + "|scope=" + (scope == null ? "" : scope);
    }

    private static CompiledPatterns compileImmediateIfCheap(Level level, ItemStack stack, boolean keepByProduct) {
        WildcardPatternLogic logic = WildcardPatternLogic.on(stack);
        if (logic.getMode() == WildcardPatternMode.CRAFTING) {
            CompiledPatterns configuredCrafting = compileImmediateConfiguredCrafting(level, logic, keepByProduct);
            if (configuredCrafting != null) {
                return configuredCrafting;
            }
        }

        if (logic.getMode() != WildcardPatternMode.PROCESSING
                || logic.usesRecipeExpansion()
                || logic.usesMaterialExpansion()) {
            return null;
        }

        IPatternDetails candidate = logic.generateMaterialPatternCandidate(GTMaterials.NULL, level);
        if (candidate == null) {
            return CompiledPatterns.empty();
        }

        return compileImmediateCandidates(level, logic, keepByProduct, List.of(candidate));
    }

    private static CompiledPatterns compileImmediateConfiguredCrafting(Level level, WildcardPatternLogic logic,
            boolean keepByProduct) {
        List<IPatternDetails> candidates = logic.generateConfiguredCraftingPatterns(level);
        if (candidates.isEmpty()) {
            return logic.canUseExactCraftingLookup() ? CompiledPatterns.empty() : null;
        }
        return compileImmediateCandidates(level, logic, keepByProduct, candidates);
    }

    private static CompiledPatterns compileImmediateCandidates(Level level, WildcardPatternLogic logic,
            boolean keepByProduct, List<IPatternDetails> candidates) {
        List<IPatternDetails> rawPatterns = new ArrayList<>();
        List<IPatternDetails> preparedPatterns = new ArrayList<>();
        List<IPatternDetails> visiblePatterns = new ArrayList<>();
        Set<String> rawIdentities = new LinkedHashSet<>();
        Set<String> preparedFingerprints = new LinkedHashSet<>();
        Set<String> visibleFingerprints = new LinkedHashSet<>();
        for (IPatternDetails candidate : candidates) {
            IPatternDetails adjusted = UniversalPatternSupport.adjustByProduct(candidate, level, keepByProduct);
            if (adjusted == null) {
                continue;
            }
            String rawIdentity = logic.patternIdentity(adjusted);
            if (rawIdentities.add(rawIdentity)) {
                rawPatterns.add(adjusted);
            }
            if (logic.getMode() == WildcardPatternMode.PROCESSING
                    && UniversalPatternLegalityFilter.shouldValidateFixedProcessingCandidate(adjusted)
                    && !UniversalPatternLegalityFilter.isLegalFixedProcessingCandidate(logic, adjusted, level)) {
                continue;
            }
            String fingerprint = UniversalPatternLegalityFilter.ioFingerprint(adjusted);
            if (preparedFingerprints.add(fingerprint)) {
                preparedPatterns.add(adjusted);
            }
            if (!WildcardRecipeBlacklistSupport.containsAny(logic.getRecipeBlacklist(), adjusted)
                    && visibleFingerprints.add(fingerprint)) {
                visiblePatterns.add(adjusted);
            }
        }
        return new CompiledPatterns(List.copyOf(rawPatterns), List.copyOf(preparedPatterns),
                List.copyOf(visiblePatterns));
    }

    public record CompiledPatterns(List<IPatternDetails> rawPatterns, List<IPatternDetails> preparedPatterns,
            List<IPatternDetails> visiblePatterns) {
        public static CompiledPatterns empty() {
            return new CompiledPatterns(List.of(), List.of(), List.of());
        }

        private CompiledPatterns copyFor(Level level) {
            return this;
        }
    }

    private enum Phase {
        INIT,
        CRAFTING_EXACT,
        CRAFTING_RECIPES,
        PROCESSING_RECIPES,
        PROCESSING_MATERIALS,
        PROCESSING_SINGLE,
        DONE
    }

    private static final class CompileJob {
        private final String key;
        private final ItemStack stack;
        private final boolean keepByProduct;
        private final String scope;
        private final long createdAtNanos = System.nanoTime();
        private final List<Runnable> callbacks = new ArrayList<>();
        private final List<IPatternDetails> rawPatterns = new ArrayList<>();
        private final List<IPatternDetails> preparedPatterns = new ArrayList<>();
        private final List<IPatternDetails> visiblePatterns = new ArrayList<>();
        private final Set<String> rawIdentities = new HashSet<>();
        private final Set<String> preparedFingerprints = new LinkedHashSet<>();
        private final Set<String> visibleFingerprints = new LinkedHashSet<>();
        private WildcardPatternLogic logic;
        private WildcardPatternMode mode;
        private Phase phase = Phase.INIT;
        private boolean requiresProcessingLegality;
        private Iterator<CraftingRecipe> craftingRecipes = Collections.emptyIterator();
        private Iterator<Recipe<?>> processingRecipes = Collections.emptyIterator();
        private Iterator<Material> materials = Collections.emptyIterator();
        private List<IPatternDetails> pendingRecipePatterns = List.of();
        private IPatternDetails pendingAdjustedPattern;
        private UniversalPatternLegalityFilter.IncrementalLegalityCheck pendingLegalityCheck;
        private int pendingIndex;

        private CompileJob(String key, ItemStack stack, boolean keepByProduct, boolean fullOutputs, String scope) {
            this.key = key;
            this.stack = stack;
            this.keepByProduct = keepByProduct;
            this.scope = scope == null ? "" : scope;
        }

        private String key() {
            return this.key;
        }

        private String scope() {
            return this.scope;
        }

        private long createdAtNanos() {
            return this.createdAtNanos;
        }

        private void addCallback(Runnable callback) {
            if (callback != null) {
                this.callbacks.add(callback);
            }
        }

        private void process(Level level, long deadline) {
            int processed = 0;
            while (!isComplete() && processed < maxCandidatesPerTick() && System.nanoTime() < deadline) {
                if (this.pendingLegalityCheck != null) {
                    if (!processPendingLegality(deadline)) {
                        return;
                    }
                    processed++;
                    continue;
                }

                if (this.phase == Phase.INIT) {
                    initialize(level);
                    continue;
                }

                processed++;
                switch (this.phase) {
                    case CRAFTING_EXACT -> {
                        addCandidates(this.logic.generateExactCraftingPatterns(level), level);
                        this.phase = Phase.DONE;
                    }
                    case CRAFTING_RECIPES -> processCraftingRecipe(level);
                    case PROCESSING_RECIPES -> processProcessingRecipe(level, deadline);
                    case PROCESSING_MATERIALS -> processMaterial(level);
                    case PROCESSING_SINGLE -> {
                        addCandidate(this.logic.generateMaterialPatternCandidate(GTMaterials.NULL, level), level);
                        this.phase = Phase.DONE;
                    }
                    case INIT, DONE -> {
                    }
                }
            }
        }

        private int maxCandidatesPerTick() {
            return this.phase == Phase.PROCESSING_MATERIALS
                    ? MAX_MATERIAL_CANDIDATES_PER_TICK
                    : MAX_CANDIDATES_PER_TICK;
        }

        private void initialize(Level level) {
            this.logic = WildcardPatternLogic.on(this.stack);
            this.mode = this.logic.getMode();
            if (this.mode == WildcardPatternMode.CRAFTING) {
                if (this.logic.canUseExactCraftingLookup()) {
                    this.phase = Phase.CRAFTING_EXACT;
                    return;
                }
                this.craftingRecipes = this.logic.craftingRecipeCandidateIterator(level);
                this.phase = this.craftingRecipes.hasNext() ? Phase.CRAFTING_RECIPES : Phase.DONE;
                return;
            }

            if (this.logic.usesRecipeExpansion()) {
                this.requiresProcessingLegality = true;
                this.processingRecipes = this.logic.recipeExpansionCandidateIterator(level);
                this.phase = this.processingRecipes.hasNext() ? Phase.PROCESSING_RECIPES : Phase.DONE;
                return;
            }

            if (this.logic.usesMaterialExpansion()) {
                this.requiresProcessingLegality = true;
                this.materials = this.logic.materialExpansionCandidateIterator();
                this.phase = this.materials.hasNext() ? Phase.PROCESSING_MATERIALS : Phase.DONE;
                return;
            }

            this.phase = Phase.PROCESSING_SINGLE;
        }

        private void processCraftingRecipe(Level level) {
            if (!this.craftingRecipes.hasNext()) {
                this.phase = Phase.DONE;
                return;
            }
            addCandidate(this.logic.generateCraftingPatternCandidate(this.craftingRecipes.next(), level), level);
        }

        private void processProcessingRecipe(Level level, long deadline) {
            while (this.pendingIndex >= this.pendingRecipePatterns.size()) {
                if (System.nanoTime() >= deadline) {
                    return;
                }
                if (!this.processingRecipes.hasNext()) {
                    this.phase = Phase.DONE;
                    return;
                }
                this.pendingRecipePatterns = this.logic.generateRecipePatternCandidates(this.processingRecipes.next(),
                        level);
                this.pendingIndex = 0;
                if (!this.pendingRecipePatterns.isEmpty()) {
                    break;
                }
                return;
            }

            addCandidate(this.pendingRecipePatterns.get(this.pendingIndex), level);
            this.pendingIndex++;
        }

        private void processMaterial(Level level) {
            if (!this.materials.hasNext()) {
                this.phase = Phase.DONE;
                return;
            }

            Material material = this.materials.next();
            if (this.logic.test(material)) {
                addCandidate(this.logic.generateMaterialPatternCandidate(material, level), level);
            }
        }

        private void addCandidates(List<IPatternDetails> candidates, Level level) {
            if (candidates == null || candidates.isEmpty()) {
                return;
            }
            for (IPatternDetails candidate : candidates) {
                addCandidate(candidate, level);
            }
        }

        private void addCandidate(IPatternDetails candidate, Level level) {
            IPatternDetails adjusted = UniversalPatternSupport.adjustByProduct(candidate, level, this.keepByProduct);
            if (adjusted == null) {
                return;
            }

            String rawIdentity = this.logic.patternIdentity(adjusted);
            if (this.rawIdentities.add(rawIdentity)) {
                this.rawPatterns.add(adjusted);
            }

            if (this.mode == WildcardPatternMode.PROCESSING && this.requiresProcessingLegality) {
                this.pendingAdjustedPattern = adjusted;
                this.pendingLegalityCheck = UniversalPatternLegalityFilter.createIncrementalLegalityCheck(adjusted, level);
                return;
            }

            addPreparedCandidate(adjusted);
        }

        private boolean processPendingLegality(long deadline) {
            if (this.pendingLegalityCheck == null) {
                return true;
            }
            this.pendingLegalityCheck.advance(deadline, MAX_LEGALITY_RECIPES_PER_TICK);
            if (!this.pendingLegalityCheck.isComplete()) {
                return false;
            }
            if (this.pendingLegalityCheck.isLegal()) {
                addPreparedCandidate(this.pendingAdjustedPattern);
            }
            this.pendingAdjustedPattern = null;
            this.pendingLegalityCheck = null;
            return true;
        }

        private void addPreparedCandidate(IPatternDetails adjusted) {
            String fingerprint = UniversalPatternLegalityFilter.ioFingerprint(adjusted);
            if (this.preparedFingerprints.add(fingerprint)) {
                this.preparedPatterns.add(adjusted);
            }
            if (!WildcardRecipeBlacklistSupport.containsAny(this.logic.getRecipeBlacklist(), adjusted)
                    && this.visibleFingerprints.add(fingerprint)) {
                this.visiblePatterns.add(adjusted);
            }
        }

        private boolean isComplete() {
            return this.phase == Phase.DONE;
        }

        private CompiledPatterns finish(Level level) {
            return new CompiledPatterns(
                    List.copyOf(this.rawPatterns),
                    List.copyOf(this.preparedPatterns),
                    List.copyOf(this.visiblePatterns));
        }

        private void runCallbacks() {
            List<Runnable> callbacks = List.copyOf(this.callbacks);
            this.callbacks.clear();
            for (Runnable callback : callbacks) {
                try {
                    callback.run();
                } catch (RuntimeException exception) {
                    BroadenedAeMod.LOGGER.debug("Wildcard compile callback failed.", exception);
                }
            }
        }
    }
}
