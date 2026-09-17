package io.github.ydmq.broadenedae.core.universalpattern.reborn.ui;

import appeng.api.crafting.IPatternDetails;
import appeng.api.crafting.IPatternDetails.IInput;
import appeng.api.stacks.GenericStack;
import com.mojang.serialization.JsonOps;
import io.github.ydmq.broadenedae.FeatureToggles;
import io.github.ydmq.broadenedae.core.nbt.ItemStackData;
import io.github.ydmq.broadenedae.core.universalpattern.TextSearchSupport;
import io.github.ydmq.broadenedae.core.universalpattern.UniversalPatternSupport;
import io.github.ydmq.broadenedae.core.universalpattern.WildcardPatternCompileService;
import io.github.ydmq.broadenedae.core.universalpattern.WildcardPatternGuiSummary;
import io.github.ydmq.broadenedae.core.universalpattern.WildcardPatternPreviewHelper;
import io.netty.buffer.Unpooled;
import io.github.ydmq.broadenedae.core.universalpattern.reborn.WildcardPatternLogic;
import io.github.ydmq.broadenedae.core.universalpattern.reborn.WildcardPatternMode;
import io.github.ydmq.broadenedae.core.universalpattern.reborn.WildcardRecipeBlacklistSupport;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Collectors;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.network.connection.ConnectionType;

public final class WildcardPreparedSnapshotManager {
    private static final int PREVIEW_LIMIT = 6;
    private static final String SNAPSHOT_SOURCE_SESSION_LOCAL = "session_local_prepare";
    private static final String SNAPSHOT_SOURCE_ASYNC_PENDING = "async_pending";
    private static final String SNAPSHOT_SCHEMA_VERSION = "1";
    private static final Field RECIPE_MANAGER_BY_NAME_FIELD = findRecipeManagerByNameField();
    private static final AtomicReference<DiagnosticsSnapshot> LAST_DIAGNOSTICS = new AtomicReference<>(
            DiagnosticsSnapshot.empty());
    private static final Map<Object, String> RECIPE_REVISION_TOKEN_CACHE = Collections.synchronizedMap(new WeakHashMap<>());

    private final Level level;
    private final Object legalityCacheOwner = new Object();
    private final Diagnostics diagnostics = new Diagnostics();
    private PreparedSnapshot currentSnapshot;
    private PageNavigationHandoff pendingPageNavigationHandoff;

    public WildcardPreparedSnapshotManager(Level level) {
        this.level = level;
    }

    public PrepareResult prepare(ItemStack stack) {
        ItemStack preparedStack = stack == null ? ItemStack.EMPTY : stack.copy();
        if (preparedStack.isEmpty() || this.level == null) {
            PreparedSnapshot empty = PreparedSnapshot.empty();
            this.currentSnapshot = empty;
            this.diagnostics.recordPrepare(empty, 0L, false);
            publishDiagnostics();
            return new PrepareResult(preparedStack, empty, false, 0L);
        }

        String revisionOracle = createRevisionOracle(preparedStack);
        PreparedSnapshot cached = this.currentSnapshot;
        if (cached != null && revisionOracle.equals(cached.revisionOracle()) && !isAsyncPending(cached)) {
            PreparedSnapshot projected = applyVisibleProjection(cached, preparedStack);
            this.currentSnapshot = projected;
            this.diagnostics.recordPrepare(projected, 0L, false);
            publishDiagnostics();
            return new PrepareResult(preparedStack, projected, false, 0L);
        }

        WildcardPatternCompileService.pump(this.level, 500_000L);
        var compiled = WildcardPatternCompileService.getOrQueue(this.level, preparedStack,
                UniversalPatternSupport.shouldKeepByProduct(false), true, "ui:wildcard-held-item",
                this.legalityCacheOwner, null);
        if (compiled == null) {
            PreparedSnapshot pending = pendingSnapshot(preparedStack, revisionOracle);
            this.currentSnapshot = pending;
            this.diagnostics.recordPrepare(pending, 0L, false);
            publishDiagnostics();
            return new PrepareResult(preparedStack, pending, false, 0L);
        }

        long startedAtNanos = System.nanoTime();
        PreparedSnapshot snapshot = applyVisibleProjection(buildSnapshot(preparedStack, revisionOracle, compiled),
                preparedStack);
        long prepareMillis = Math.max(0L, (System.nanoTime() - startedAtNanos) / 1_000_000L);
        this.currentSnapshot = snapshot;
        this.diagnostics.recordPrepare(snapshot, prepareMillis, true);
        publishDiagnostics();
        return new PrepareResult(preparedStack, snapshot, true, prepareMillis);
    }

    public PreparedSnapshot currentSnapshot() {
        return this.currentSnapshot == null ? PreparedSnapshot.empty() : this.currentSnapshot;
    }

    public boolean hasCurrentSnapshot() {
        return this.currentSnapshot != null;
    }

    public void recordMainPageReady(PreparedSnapshot snapshot) {
        this.diagnostics.recordMainPage(snapshot);
        publishDiagnostics();
    }

    public void recordBlacklistPageReady(PreparedSnapshot snapshot, boolean triggeredNewFullPrepare) {
        this.diagnostics.recordBlacklistPage(snapshot, triggeredNewFullPrepare);
        publishDiagnostics();
    }

    public void recordCraftingDraftChange(String draftIdentity, boolean fullRecompute, long recomputeLatencyMillis) {
        this.diagnostics.recordDraftChange(draftIdentity, fullRecompute, recomputeLatencyMillis);
        publishDiagnostics();
    }

    public static DiagnosticsSnapshot latestDiagnostics() {
        return LAST_DIAGNOSTICS.get();
    }

    public void resetSession() {
        this.currentSnapshot = null;
        this.pendingPageNavigationHandoff = null;
        this.diagnostics.reset();
        publishDiagnostics();
    }

    public void recordPageNavigationHandoff(PreparedSnapshot snapshot, String savedSignature,
            boolean triggeredNewFullPrepare, long prepareMillis) {
        this.pendingPageNavigationHandoff = new PageNavigationHandoff(
                snapshot == null ? PreparedSnapshot.empty() : snapshot,
                savedSignature == null ? "" : savedSignature,
                triggeredNewFullPrepare,
                Math.max(0L, prepareMillis));
    }

    public PageNavigationHandoff consumePageNavigationHandoff() {
        PageNavigationHandoff handoff = this.pendingPageNavigationHandoff;
        this.pendingPageNavigationHandoff = null;
        return handoff;
    }

    private void publishDiagnostics() {
        LAST_DIAGNOSTICS.set(this.diagnostics.snapshot());
    }

    private PreparedSnapshot buildSnapshot(ItemStack preparedStack, String revisionOracle,
            WildcardPatternCompileService.CompiledPatterns compiled) {
        WildcardPatternLogic logic = WildcardPatternLogic.on(preparedStack);
        List<IPatternDetails> decodedPatterns = compiled.rawPatterns();
        List<IPatternDetails> preparedPatterns = compiled.preparedPatterns();
        List<IPatternDetails> visiblePatterns = WildcardRecipeBlacklistSupport.filter(preparedPatterns,
                logic.getRecipeBlacklist());

        List<PreparedPatternEntry> preparedEntries = preparedPatterns.stream()
                .map(WildcardPreparedSnapshotManager::createPreparedEntry)
                .toList();
        List<PreparedPatternEntry> visibleEntries = preparedPatterns == visiblePatterns
                ? preparedEntries
                : visiblePatterns.stream()
                        .map(WildcardPreparedSnapshotManager::createPreparedEntry)
                        .toList();

        return new PreparedSnapshot(
                revisionOracle,
                revisionOracle,
                SNAPSHOT_SOURCE_SESSION_LOCAL,
                logic.getMode(),
                decodedPatterns.size(),
                preparedEntries.size(),
                visibleEntries.size(),
                fingerprintHash(preparedEntries),
                previewCountText(decodedPatterns.size(), visibleEntries.size()),
                List.copyOf(visibleEntries),
                List.copyOf(preparedEntries));
    }

    private static PreparedSnapshot pendingSnapshot(ItemStack preparedStack, String revisionOracle) {
        WildcardPatternMode mode = preparedStack == null || preparedStack.isEmpty()
                ? WildcardPatternMode.PROCESSING
                : WildcardPatternLogic.on(preparedStack).getMode();
        return new PreparedSnapshot(
                revisionOracle,
                revisionOracle,
                SNAPSHOT_SOURCE_ASYNC_PENDING,
                mode,
                0,
                0,
                0,
                "0",
                previewCountText(0, 0),
                List.of(),
                List.of());
    }

    public static boolean isAsyncPending(PreparedSnapshot snapshot) {
        return snapshot != null && SNAPSHOT_SOURCE_ASYNC_PENDING.equals(snapshot.source());
    }

    static PreparedSnapshot applyVisibleProjection(PreparedSnapshot baseSnapshot, List<String> recipeBlacklist) {
        if (baseSnapshot == null) {
            return PreparedSnapshot.empty();
        }

        List<PreparedPatternEntry> visibleEntries;
        List<String> normalizedBlacklist = WildcardRecipeBlacklistSupport.normalize(recipeBlacklist);
        if (normalizedBlacklist.isEmpty()) {
            visibleEntries = baseSnapshot.preparedEntries();
        } else {
            Set<String> blacklistSet = new LinkedHashSet<>(normalizedBlacklist);
            visibleEntries = baseSnapshot.preparedEntries().stream()
                    .filter(entry -> entry != null && entry.fingerprintAliases().stream()
                            .noneMatch(blacklistSet::contains))
                    .toList();
        }

        if (visibleEntries.equals(baseSnapshot.entries())) {
            return baseSnapshot;
        }

        return new PreparedSnapshot(
                baseSnapshot.id(),
                baseSnapshot.revisionOracle(),
                baseSnapshot.source(),
                baseSnapshot.mode(),
                baseSnapshot.rawPatternCount(),
                baseSnapshot.preparedPatternCount(),
                visibleEntries.size(),
                baseSnapshot.fingerprintHash(),
                previewCountText(baseSnapshot.rawPatternCount(), visibleEntries.size()),
                List.copyOf(visibleEntries),
                List.copyOf(baseSnapshot.preparedEntries()));
    }

    private static PreparedSnapshot applyVisibleProjection(PreparedSnapshot baseSnapshot, ItemStack preparedStack) {
        return applyVisibleProjection(baseSnapshot, WildcardPatternLogic.on(preparedStack).getRecipeBlacklist());
    }

    private String createRevisionOracle(ItemStack preparedStack) {
        String runtimeSignature = "universal=" + FeatureToggles.isUniversalPatternEnabled()
                + "|level=" + (this.level == null ? "<none>" : this.level.dimension().location())
                + "|recipes=" + recipeDataRevision(this.level);
        return WildcardPatternLogic.cacheIdentityIgnoringRecipeBlacklist(preparedStack)
                + "|runtime=" + runtimeSignature
                + "|snapshotSchema=" + SNAPSHOT_SCHEMA_VERSION;
    }

    private static String recipeDataRevision(Level level) {
        if (level == null) {
            return "<none>";
        }

        RecipeManager recipeManager = level.getRecipeManager();
        Object byNameMap = extractByNameMap(recipeManager);
        if (byNameMap != null) {
            String cached = RECIPE_REVISION_TOKEN_CACHE.get(byNameMap);
            if (cached != null) {
                return cached;
            }

            int recipeCount = byNameMap instanceof Map<?, ?> rawMap ? rawMap.size() : recipeManager.getRecipes().size();
            String computed = recipeCount + ":" + Integer.toHexString(System.identityHashCode(byNameMap));
            RECIPE_REVISION_TOKEN_CACHE.put(byNameMap, computed);
            return computed;
        }

        return recipeManager.getRecipes().size() + ":" + Integer.toHexString(System.identityHashCode(recipeManager));
    }

    private static String buildRecipeRevision(Map<ResourceLocation, Recipe<?>> recipesById, RegistryAccess registryAccess) {
        MessageDigest digest = newSha256Digest();
        recipesById.entrySet().stream()
                .sorted(Map.Entry.comparingByKey())
                .forEach(entry -> updateDigestWithRecipe(digest, entry.getKey(), entry.getValue(), registryAccess));
        return recipesById.size() + ":" + HexFormat.of().formatHex(digest.digest());
    }

    private static MessageDigest newSha256Digest() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (Exception exception) {
            throw new IllegalStateException("Unable to create SHA-256 digest for wildcard recipe revision.", exception);
        }
    }

    private static Object extractByNameMap(RecipeManager recipeManager) {
        if (recipeManager == null || RECIPE_MANAGER_BY_NAME_FIELD == null) {
            return null;
        }

        try {
            return RECIPE_MANAGER_BY_NAME_FIELD.get(recipeManager);
        } catch (IllegalAccessException ignored) {
            return null;
        }
    }

    @SuppressWarnings("unchecked")
    private static Map<ResourceLocation, Recipe<?>> extractRecipesById(Object byNameMap) {
        if (!(byNameMap instanceof Map<?, ?> rawMap) || rawMap.isEmpty()) {
            return null;
        }

        var recipes = new LinkedHashMap<ResourceLocation, Recipe<?>>(rawMap.size());
        for (var entry : rawMap.entrySet()) {
            if (!(entry.getKey() instanceof ResourceLocation recipeId) || !(entry.getValue() instanceof Recipe<?> recipe)) {
                continue;
            }
            recipes.put(recipeId, recipe);
        }
        return recipes.isEmpty() ? null : recipes;
    }

    private static void updateDigestWithRecipe(MessageDigest digest, ResourceLocation recipeId, Recipe<?> recipe,
            RegistryAccess registryAccess) {
        digest.update(recipeId.toString().getBytes(StandardCharsets.UTF_8));
        digest.update((byte) '\n');
        if (recipe == null) {
            digest.update((byte) 0);
            return;
        }

        ResourceLocation serializerId = BuiltInRegistries.RECIPE_SERIALIZER.getKey(recipe.getSerializer());
        if (serializerId != null) {
            digest.update(serializerId.toString().getBytes(StandardCharsets.UTF_8));
        } else {
            digest.update(recipe.getSerializer().getClass().getName().getBytes(StandardCharsets.UTF_8));
        }
        digest.update((byte) '\n');

        RegistryFriendlyByteBuf buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), registryAccess,
                ConnectionType.OTHER);
        try {
            writeRecipeToBuffer(recipe, buffer);
            byte[] serialized = new byte[buffer.readableBytes()];
            buffer.getBytes(0, serialized);
            digest.update(serialized);
        } catch (Throwable ignored) {
            digest.update(recipe.getType().toString().getBytes(StandardCharsets.UTF_8));
            digest.update((byte) '\n');
            digest.update(ItemStackData.saveStack(recipe.getResultItem(registryAccess))
                    .toString()
                    .getBytes(StandardCharsets.UTF_8));
            digest.update((byte) '\n');
            recipe.getIngredients().forEach(ingredient -> {
                digest.update(Ingredient.CODEC.encodeStart(JsonOps.INSTANCE, ingredient)
                        .result()
                        .map(Object::toString)
                        .orElse("")
                        .getBytes(StandardCharsets.UTF_8));
                digest.update((byte) '\n');
            });
        } finally {
            buffer.release();
        }
    }

    @SuppressWarnings({ "rawtypes", "unchecked" })
    private static void writeRecipeToBuffer(Recipe<?> recipe, RegistryFriendlyByteBuf buffer) {
        RecipeSerializer serializer = recipe.getSerializer();
        serializer.streamCodec().encode(buffer, recipe);
    }

    private static Field findRecipeManagerByNameField() {
        try {
            Field field = RecipeManager.class.getDeclaredField("byName");
            field.setAccessible(true);
            return field;
        } catch (ReflectiveOperationException ignored) {
            return null;
        }
    }

    private static PreparedPatternEntry createPreparedEntry(IPatternDetails details) {
        String fingerprint = WildcardRecipeBlacklistSupport.fingerprint(details);
        List<String> fingerprintAliases = WildcardRecipeBlacklistSupport.fingerprintAliases(details);
        String label = WildcardPatternGuiSummary.describe(details);
        return new PreparedPatternEntry(
                fingerprint,
                fingerprintAliases,
                label,
                TextSearchSupport.compile(label),
                WildcardPatternPreviewHelper.getDisplayStack(details).copy(),
                WildcardPatternPreviewHelper.createPatternViewStack(details).copy(),
                Arrays.stream(details.getInputs())
                        .map(WildcardPreparedSnapshotManager::toInputStack)
                        .filter(Objects::nonNull)
                        .limit(PREVIEW_LIMIT)
                        .toList(),
                details.getOutputs().stream()
                        .filter(Objects::nonNull)
                        .map(stack -> new GenericStack(stack.what(), stack.amount()))
                        .filter(WildcardPreparedSnapshotManager::isVisibleStack)
                        .limit(PREVIEW_LIMIT)
                        .toList());
    }

    private static String previewCountText(int rawCount, int visibleCount) {
        return Component.translatable("wildcard_pattern_reborn.ui.preview_counts",
                visibleCount, Math.max(0, rawCount - visibleCount)).getString();
    }

    private static String fingerprintHash(List<PreparedPatternEntry> entries) {
        String joined = entries.stream()
                .map(PreparedPatternEntry::fingerprint)
                .collect(Collectors.joining(";"));
        return Integer.toUnsignedString(joined.hashCode());
    }

    private static GenericStack toInputStack(IInput input) {
        if (input == null || input.getPossibleInputs().length == 0 || input.getPossibleInputs()[0] == null) {
            return null;
        }
        GenericStack template = input.getPossibleInputs()[0];
        return new GenericStack(template.what(), template.amount() * input.getMultiplier());
    }

    private static boolean isVisibleStack(GenericStack stack) {
        return stack != null && stack.what() != null && stack.amount() > 0;
    }

    public record PrepareResult(ItemStack preparedStack, PreparedSnapshot snapshot, boolean recomputed,
            long prepareMillis) {
    }

    public record PageNavigationHandoff(PreparedSnapshot snapshot, String savedSignature,
            boolean triggeredNewFullPrepare, long prepareMillis) {
    }

    public record PreparedSnapshot(String id, String revisionOracle, String source, WildcardPatternMode mode,
            int rawPatternCount, int preparedPatternCount, int visiblePatternCount, String fingerprintHash,
            String previewCountText, List<PreparedPatternEntry> entries, List<PreparedPatternEntry> preparedEntries) {
        public static PreparedSnapshot empty() {
            return new PreparedSnapshot("empty", "empty", SNAPSHOT_SOURCE_SESSION_LOCAL,
                    WildcardPatternMode.PROCESSING, 0, 0, 0, "0",
                    WildcardPreparedSnapshotManager.previewCountText(0, 0), List.of(), List.of());
        }
    }

    public static final class PreparedPatternEntry {
        private final String fingerprint;
        private final List<String> fingerprintAliases;
        private final String label;
        private final TextSearchSupport.SearchKey searchKey;
        private final ItemStack displayStack;
        private final ItemStack patternViewStack;
        private final List<GenericStack> inputPreview;
        private final List<GenericStack> outputPreview;

        public PreparedPatternEntry(String fingerprint, List<String> fingerprintAliases, String label,
                TextSearchSupport.SearchKey searchKey, ItemStack displayStack, ItemStack patternViewStack,
                List<GenericStack> inputPreview, List<GenericStack> outputPreview) {
            this.fingerprint = fingerprint;
            this.fingerprintAliases = List.copyOf(fingerprintAliases == null || fingerprintAliases.isEmpty()
                    ? List.of(fingerprint)
                    : fingerprintAliases);
            this.label = label;
            this.searchKey = searchKey;
            this.displayStack = displayStack == null ? null : displayStack.copy();
            this.patternViewStack = patternViewStack == null ? null : patternViewStack.copy();
            this.inputPreview = List.copyOf(inputPreview);
            this.outputPreview = List.copyOf(outputPreview);
        }

        public String fingerprint() {
            return this.fingerprint;
        }

        public List<String> fingerprintAliases() {
            return this.fingerprintAliases;
        }

        public String label() {
            return this.label;
        }

        public TextSearchSupport.SearchKey searchKey() {
            return this.searchKey;
        }

        public List<GenericStack> inputPreview() {
            return this.inputPreview;
        }

        public List<GenericStack> outputPreview() {
            return this.outputPreview;
        }

        public ItemStack displayStackCopy() {
            return this.displayStack == null ? ItemStack.EMPTY : this.displayStack.copy();
        }

        public ItemStack patternViewStackCopy() {
            return this.patternViewStack == null ? ItemStack.EMPTY : this.patternViewStack.copy();
        }

        public boolean hasRenderablePreview() {
            return (this.displayStack != null && !this.displayStack.isEmpty())
                    || (this.patternViewStack != null && !this.patternViewStack.isEmpty());
        }
    }

    public record DiagnosticsSnapshot(
            String sessionId,
            String revisionOracle,
            long singlePrepareEstimateMs,
            String preparedSnapshotId,
            String preparedSnapshotSource,
            int preparedPatternCount,
            String preparedFingerprintHash,
            String mainPagePreparedSnapshotId,
            int mainPagePreparedPatternCount,
            String mainPagePreparedFingerprintHash,
            String blacklistPagePreparedSnapshotId,
            int blacklistPagePreparedPatternCount,
            String blacklistPagePreparedFingerprintHash,
            boolean blacklistTriggeredNewFullPrepare,
            int meaningfulDraftChangeCount,
            int fullRecomputeCount,
            List<DraftMetric> draftMetrics,
            boolean persistentHydrateGateOpen) {
        public static DiagnosticsSnapshot empty() {
            return new DiagnosticsSnapshot("", "", 0L, "", SNAPSHOT_SOURCE_SESSION_LOCAL, 0, "",
                    "", 0, "", "", 0, "", false, 0, 0, List.of(), false);
        }
    }

    public record DraftMetric(String draftIdentity, int recomputeCount, long recomputeLatencyMs) {
    }

    private static final class Diagnostics {
        private final String sessionId = UUID.randomUUID().toString();
        private String revisionOracle = "";
        private long singlePrepareEstimateMs;
        private String preparedSnapshotId = "";
        private String preparedSnapshotSource = SNAPSHOT_SOURCE_SESSION_LOCAL;
        private int preparedPatternCount;
        private String preparedFingerprintHash = "";
        private String mainPagePreparedSnapshotId = "";
        private int mainPagePreparedPatternCount;
        private String mainPagePreparedFingerprintHash = "";
        private String blacklistPagePreparedSnapshotId = "";
        private int blacklistPagePreparedPatternCount;
        private String blacklistPagePreparedFingerprintHash = "";
        private boolean blacklistTriggeredNewFullPrepare;
        private int meaningfulDraftChangeCount;
        private int fullRecomputeCount;
        private final Map<String, MutableDraftMetric> draftMetrics = new LinkedHashMap<>();

        private void reset() {
            this.revisionOracle = "";
            this.singlePrepareEstimateMs = 0L;
            this.preparedSnapshotId = "";
            this.preparedSnapshotSource = SNAPSHOT_SOURCE_SESSION_LOCAL;
            this.preparedPatternCount = 0;
            this.preparedFingerprintHash = "";
            this.mainPagePreparedSnapshotId = "";
            this.mainPagePreparedPatternCount = 0;
            this.mainPagePreparedFingerprintHash = "";
            this.blacklistPagePreparedSnapshotId = "";
            this.blacklistPagePreparedPatternCount = 0;
            this.blacklistPagePreparedFingerprintHash = "";
            this.blacklistTriggeredNewFullPrepare = false;
            this.meaningfulDraftChangeCount = 0;
            this.fullRecomputeCount = 0;
            this.draftMetrics.clear();
        }

        private void recordPrepare(PreparedSnapshot snapshot, long prepareMillis, boolean recomputed) {
            this.revisionOracle = snapshot.revisionOracle();
            this.preparedSnapshotId = snapshot.id();
            this.preparedSnapshotSource = snapshot.source();
            this.preparedPatternCount = snapshot.preparedPatternCount();
            this.preparedFingerprintHash = snapshot.fingerprintHash();
            if (recomputed) {
                this.singlePrepareEstimateMs = prepareMillis;
            }
        }

        private void recordMainPage(PreparedSnapshot snapshot) {
            this.mainPagePreparedSnapshotId = snapshot.id();
            this.mainPagePreparedPatternCount = snapshot.preparedPatternCount();
            this.mainPagePreparedFingerprintHash = snapshot.fingerprintHash();
        }

        private void recordBlacklistPage(PreparedSnapshot snapshot, boolean triggeredNewFullPrepare) {
            this.blacklistPagePreparedSnapshotId = snapshot.id();
            this.blacklistPagePreparedPatternCount = snapshot.preparedPatternCount();
            this.blacklistPagePreparedFingerprintHash = snapshot.fingerprintHash();
            this.blacklistTriggeredNewFullPrepare = triggeredNewFullPrepare;
        }

        private void recordDraftChange(String draftIdentity, boolean fullRecompute, long recomputeLatencyMillis) {
            String normalizedIdentity = draftIdentity == null ? "" : draftIdentity.toLowerCase(Locale.ROOT);
            this.meaningfulDraftChangeCount++;
            if (fullRecompute) {
                this.fullRecomputeCount++;
            }
            MutableDraftMetric metric = this.draftMetrics.computeIfAbsent(normalizedIdentity,
                    key -> new MutableDraftMetric(draftIdentity == null ? "" : draftIdentity));
            metric.recomputeCount += fullRecompute ? 1 : 0;
            metric.recomputeLatencyMs = Math.max(metric.recomputeLatencyMs, recomputeLatencyMillis);
        }

        private DiagnosticsSnapshot snapshot() {
            return new DiagnosticsSnapshot(
                    this.sessionId,
                    this.revisionOracle,
                    this.singlePrepareEstimateMs,
                    this.preparedSnapshotId,
                    this.preparedSnapshotSource,
                    this.preparedPatternCount,
                    this.preparedFingerprintHash,
                    this.mainPagePreparedSnapshotId,
                    this.mainPagePreparedPatternCount,
                    this.mainPagePreparedFingerprintHash,
                    this.blacklistPagePreparedSnapshotId,
                    this.blacklistPagePreparedPatternCount,
                    this.blacklistPagePreparedFingerprintHash,
                    this.blacklistTriggeredNewFullPrepare,
                    this.meaningfulDraftChangeCount,
                    this.fullRecomputeCount,
                    this.draftMetrics.values().stream()
                            .map(metric -> new DraftMetric(metric.draftIdentity, metric.recomputeCount,
                                    metric.recomputeLatencyMs))
                            .toList(),
                    false);
        }
    }

    private static final class MutableDraftMetric {
        private final String draftIdentity;
        private int recomputeCount;
        private long recomputeLatencyMs;

        private MutableDraftMetric(String draftIdentity) {
            this.draftIdentity = draftIdentity;
        }
    }
}
