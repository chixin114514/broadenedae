package io.github.ydmq.broadenedae.core.universalpattern.reborn.ui;

import appeng.api.stacks.AEFluidKey;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.GenericStack;
import com.gregtechceu.gtceu.api.gui.GuiTextures;
import com.gregtechceu.gtceu.api.gui.fancy.FancyMachineUIWidget;
import com.gregtechceu.gtceu.api.gui.fancy.IFancyUIProvider;
import com.gregtechceu.gtceu.api.gui.fancy.TabsWidget;
import com.lowdragmc.lowdraglib.gui.texture.GuiTextureGroup;
import com.lowdragmc.lowdraglib.gui.texture.IGuiTexture;
import com.lowdragmc.lowdraglib.gui.texture.ResourceBorderTexture;
import com.lowdragmc.lowdraglib.gui.texture.TextTexture;
import com.lowdragmc.lowdraglib.gui.widget.ButtonWidget;
import com.lowdragmc.lowdraglib.gui.widget.ImageWidget;
import com.lowdragmc.lowdraglib.gui.widget.SlotWidget;
import com.lowdragmc.lowdraglib.gui.widget.TankWidget;
import com.lowdragmc.lowdraglib.gui.widget.Widget;
import com.lowdragmc.lowdraglib.gui.widget.WidgetGroup;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;
import io.github.ydmq.broadenedae.core.nbt.ItemStackData;
import io.github.ydmq.broadenedae.core.universalpattern.TextSearchSupport;
import io.github.ydmq.broadenedae.core.universalpattern.reborn.NaiveItemTransfer;
import io.github.ydmq.broadenedae.core.universalpattern.reborn.WildcardPatternLogic;
import io.github.ydmq.broadenedae.core.universalpattern.reborn.WildcardTexts;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

public final class WildcardRecipeBlacklistFancyConfigurator implements IFancyUIProvider {
    private static final int PAGE_WIDTH = 372;
    private static final int PAGE_HEIGHT = 206;
    private static final int TITLE_Y = 6;
    private static final int COUNT_Y = 20;
    private static final int PREVIEW_SLOTS_Y = 34;
    private static final int LIST_Y = 78;
    private static final int LIST_HEIGHT = 118;
    private static final int LEFT_SLOTS_X = 28;
    private static final int RIGHT_SLOTS_X = PAGE_WIDTH - LEFT_SLOTS_X - 54;
    private static final int LIST_X = 10;
    private static final int LIST_WIDTH = PAGE_WIDTH - 20;
    private static final int ROW_HEIGHT = 20;
    private static final int SCROLLBAR_WIDTH = 6;
    private static final int SEARCH_LABEL_X = 178;
    private static final int SEARCH_FIELD_X = 206;
    private static final int SEARCH_FIELD_WIDTH = 130;

    private final Supplier<WildcardPatternLogic> logicSupplier;
    private final Supplier<IFancyUIProvider> mainTabSupplier;
    private final Consumer<ItemStack> onSave;
    private final WildcardPreparedSnapshotManager preparedSnapshots;
    private final Runnable onActivated;
    private final List<String> recipeBlacklist;
    private WildcardPatternLogic logic;
    private WidgetGroup root;
    private WidgetGroup previewInputGroup;
    private WidgetGroup previewOutputGroup;
    private com.lowdragmc.lowdraglib.gui.widget.DraggableScrollableWidgetGroup recipeList;
    private List<RecipeListEntry> currentEntries;
    private String selectedPreviewFingerprint;
    private String previewText;
    private String countText;
    private String lastSavedSignature;
    private String lastPreviewSignature;
    private String searchQuery;
    private boolean pendingDisplayedEntriesRefresh;
    private boolean pendingSaveAndPreviewRefresh;
    private FancyMachineUIWidget fancyWidget;
    private boolean pendingOpenMainPage;
    private WildcardPreparedSnapshotManager.PreparedSnapshot currentPreparedSnapshot;
    private boolean lastPrepareRecomputed;

    public WildcardRecipeBlacklistFancyConfigurator(Supplier<WildcardPatternLogic> logicSupplier,
            Supplier<IFancyUIProvider> mainTabSupplier, Consumer<ItemStack> onSave,
            WildcardPreparedSnapshotManager preparedSnapshots) {
        this(logicSupplier, mainTabSupplier, onSave, preparedSnapshots, () -> {
        });
    }

    public WildcardRecipeBlacklistFancyConfigurator(Supplier<WildcardPatternLogic> logicSupplier,
            Supplier<IFancyUIProvider> mainTabSupplier, Consumer<ItemStack> onSave,
            WildcardPreparedSnapshotManager preparedSnapshots, Runnable onActivated) {
        this.logicSupplier = logicSupplier;
        this.mainTabSupplier = mainTabSupplier;
        this.onSave = onSave;
        this.preparedSnapshots = preparedSnapshots;
        this.onActivated = onActivated == null ? () -> {
        } : onActivated;
        this.recipeBlacklist = new ArrayList<>();
        this.currentEntries = List.of();
        this.selectedPreviewFingerprint = "";
        this.previewText = "";
        this.countText = "";
        this.searchQuery = "";
        this.pendingDisplayedEntriesRefresh = false;
        this.pendingSaveAndPreviewRefresh = false;
        this.currentPreparedSnapshot = WildcardPreparedSnapshotManager.PreparedSnapshot.empty();
        this.lastPrepareRecomputed = false;
    }

    @Override
    public Widget createMainPage(FancyMachineUIWidget fancyWidget) {
        this.onActivated.run();
        reloadFromLogic(this.logicSupplier.get());
        this.fancyWidget = fancyWidget;
        this.root = new WidgetGroup(0, 0, PAGE_WIDTH, PAGE_HEIGHT) {
            @Override
            public void updateScreen() {
                if (WildcardRecipeBlacklistFancyConfigurator.this.pendingOpenMainPage) {
                    WildcardRecipeBlacklistFancyConfigurator.this.pendingOpenMainPage = false;
                    hideSideTabs();
                    navigateToMainPage();
                    return;
                }
                super.updateScreen();
                hideSideTabs();
                if (WildcardRecipeBlacklistFancyConfigurator.this.pendingSaveAndPreviewRefresh) {
                    WildcardRecipeBlacklistFancyConfigurator.this.pendingSaveAndPreviewRefresh = false;
                    ItemStack updated = autoSaveIfDirty();
                    refreshPreview(WildcardRecipeBlacklistFancyConfigurator.this.currentPreparedSnapshot,
                            ItemStackData.saveStack(updated).toString(), true);
                } else if (WildcardRecipeBlacklistFancyConfigurator.this.pendingDisplayedEntriesRefresh) {
                    WildcardRecipeBlacklistFancyConfigurator.this.pendingDisplayedEntriesRefresh = false;
                    refreshDisplayedEntries();
                }
                refreshPendingPreviewIfReady();
            }

            @Override
            public void detectAndSendChanges() {
                if (WildcardRecipeBlacklistFancyConfigurator.this.pendingOpenMainPage) {
                    WildcardRecipeBlacklistFancyConfigurator.this.pendingOpenMainPage = false;
                    hideSideTabs();
                    navigateToMainPage();
                    return;
                }
                super.detectAndSendChanges();
                if (WildcardRecipeBlacklistFancyConfigurator.this.pendingSaveAndPreviewRefresh) {
                    WildcardRecipeBlacklistFancyConfigurator.this.pendingSaveAndPreviewRefresh = false;
                    persistDraftIfDirty();
                } else if (WildcardRecipeBlacklistFancyConfigurator.this.pendingDisplayedEntriesRefresh) {
                    WildcardRecipeBlacklistFancyConfigurator.this.pendingDisplayedEntriesRefresh = false;
                }
            }
        };
        rebuild();
        return this.root;
    }

    @Override
    public IGuiTexture getTabIcon() {
        return new TextTexture(WildcardTexts.ts("wildcard_pattern_reborn.ui.recipe_blacklist_tab")).setDropShadow(false);
    }

    @Override
    public Component getTitle() {
        return Component.translatable("wildcard_pattern_reborn.ui.recipe_blacklist_page");
    }

    @Override
    public void attachSideTabs(TabsWidget tabsWidget) {
        tabsWidget.setMainTab(this.mainTabSupplier.get());
        tabsWidget.attachSubTab(this);
    }

    private void reloadFromLogic(WildcardPatternLogic logic) {
        this.logic = logic;
        reloadCurrentRecipeBlacklist(logic);
        this.lastSavedSignature = null;
        this.lastPreviewSignature = null;
        this.currentPreparedSnapshot = this.preparedSnapshots.currentSnapshot();
        this.lastPrepareRecomputed = false;
    }

    private void rebuild() {
        if (this.root == null) {
            return;
        }
        this.root.clearAllWidgets();
        this.root.addWidget(new ImageWidget(8, TITLE_Y, PAGE_WIDTH - 106, 12,
                () -> new TextTexture(this.previewText).setDropShadow(false)));
        this.root.addWidget(new ImageWidget(8, COUNT_Y, PAGE_WIDTH - 40, 10,
                () -> new TextTexture(this.countText).setDropShadow(false)));
        this.root.addWidget(createActionButton("wildcard_pattern_reborn.ui.recipe_blacklist_back_short",
                PAGE_WIDTH - 92, TITLE_Y - 1, 58, "wildcard_pattern_reborn.ui.recipe_blacklist_back",
                this::openMainPage));
        this.root.addWidget(createActionButton("wildcard_pattern_reborn.ui.recipe_blacklist_clear_short",
                PAGE_WIDTH - 26, TITLE_Y - 1, 18, "wildcard_pattern_reborn.ui.recipe_blacklist_clear",
                this::clearRecipeBlacklist));
        this.root.addWidget(new ImageWidget(SEARCH_LABEL_X, COUNT_Y, 24, 10,
                () -> new TextTexture(WildcardTexts.ts("wildcard_pattern_reborn.ui.search")).setDropShadow(false)));
        ClientSearchFieldWidget searchField = new ClientSearchFieldWidget(
                SEARCH_FIELD_X, COUNT_Y - 3, SEARCH_FIELD_WIDTH, 16, this.searchQuery, this::setSearchQuery);
        searchField.setMaxLength(64);
        searchField.setBackground(GuiTextures.CLIPBOARD_TEXT_BOX);
        this.root.addWidget(searchField);

        this.previewInputGroup = new WidgetGroup(LEFT_SLOTS_X, PREVIEW_SLOTS_Y, 54, 36);
        this.previewOutputGroup = new WidgetGroup(RIGHT_SLOTS_X, PREVIEW_SLOTS_Y, 54, 36);
        this.root.addWidget(this.previewInputGroup);
        this.root.addWidget(new Widget((PAGE_WIDTH - 15) / 2, PREVIEW_SLOTS_Y + 12, 15, 10)
                .setBackground(GuiTextures.PROGRESS_BAR_ARROW.getSubTexture(0.0, 0.0, 1.0, 0.5)));
        this.root.addWidget(this.previewOutputGroup);

        this.root.addWidget(new Widget(LIST_X - 2, LIST_Y - 2, LIST_WIDTH + 4, LIST_HEIGHT + 4)
                .setBackground(GuiTextures.DISPLAY));
        this.recipeList = new com.lowdragmc.lowdraglib.gui.widget.DraggableScrollableWidgetGroup(
                LIST_X, LIST_Y, LIST_WIDTH, LIST_HEIGHT)
                .setScrollable(true)
                .setDraggable(false)
                .setUseScissor(true)
                .setYScrollBarWidth(SCROLLBAR_WIDTH)
                .setScrollWheelDirection(
                        com.lowdragmc.lowdraglib.gui.widget.DraggableScrollableWidgetGroup.ScrollWheelDirection.VERTICAL)
                .setYBarStyle(
                        ResourceBorderTexture.BUTTON_COMMON.copy().setColor(0x22FFFFFF),
                        ResourceBorderTexture.BUTTON_COMMON.copy().setColor(0xFF8E8E8E));
        this.root.addWidget(this.recipeList);

        var handoff = this.preparedSnapshots.consumePageNavigationHandoff();
        if (handoff != null) {
            this.currentPreparedSnapshot = handoff.snapshot();
            this.lastPrepareRecomputed = handoff.triggeredNewFullPrepare();
            this.lastSavedSignature = handoff.savedSignature();
            refreshPreview(this.currentPreparedSnapshot, handoff.savedSignature(), true);
        } else {
            ItemStack updated = autoSaveIfDirty();
            refreshPreview(this.currentPreparedSnapshot, ItemStackData.saveStack(updated).toString(), true);
        }
    }

    private void refreshPreview(WildcardPreparedSnapshotManager.PreparedSnapshot snapshot, String previewSignature,
            boolean recordBlacklistReady) {
        this.currentPreparedSnapshot = snapshot == null ? this.preparedSnapshots.currentSnapshot() : snapshot;
        if (recordBlacklistReady) {
            this.preparedSnapshots.recordBlacklistPageReady(this.currentPreparedSnapshot, this.lastPrepareRecomputed);
        }
        rebuildCurrentEntries();
        this.lastPreviewSignature = previewSignature;
        refreshDisplayedEntries();
    }

    private void rebuildCurrentEntries() {
        var nextEntries = new ArrayList<RecipeListEntry>(this.currentPreparedSnapshot.preparedEntries().size());
        for (var entry : this.currentPreparedSnapshot.preparedEntries()) {
            if (entry == null) {
                continue;
            }
            nextEntries.add(new RecipeListEntry(entry,
                    entry.fingerprint(),
                    entry.label(),
                    entry.searchKey()));
        }
        this.currentEntries = List.copyOf(nextEntries);
    }

    private void rebuildRecipeList() {
        if (this.recipeList == null) {
            return;
        }
        this.recipeList.clearAllWidgets();
        int rowY = 0;
        for (var entry : displayedEntries()) {
            boolean blacklisted = isBlacklisted(entry);
            String label = shorten(entry.label(), 44);

            WidgetGroup row = new WidgetGroup(0, rowY, LIST_WIDTH - SCROLLBAR_WIDTH - 2, 18);
            row.addWidget(new Widget(0, 0, LIST_WIDTH - SCROLLBAR_WIDTH - 2, 18)
                    .setBackground(ResourceBorderTexture.BUTTON_COMMON.copy().setColor(
                            blacklisted ? 0x334F8F7A : 0x22000000)));

            ItemStack iconStack = entry.details().displayStackCopy();
            SlotWidget slotWidget = new SlotWidget(new NaiveItemTransfer(), 0, 2, 1, false, false);
            if (slotWidget.getHandler() != null && !iconStack.isEmpty()) {
                slotWidget.getHandler().set(iconStack.copy());
            }
            row.addWidget(slotWidget);

            row.addWidget(new ButtonWidget(22, 1, 294, 16,
                    new GuiTextureGroup(ResourceBorderTexture.BUTTON_COMMON.copy().setColor(0x00000000),
                            new TextTexture(label).setDropShadow(false)),
                    click -> selectPreview(entry.details(), entry.fingerprint(), entry.label())));

            ButtonWidget checkbox = new ButtonWidget(320, 1, 18, 16,
                    new GuiTextureGroup(ResourceBorderTexture.BUTTON_COMMON.copy(),
                            new TextTexture(blacklisted ? "X" : " ").setDropShadow(false)),
                    click -> toggleRecipeBlacklist(entry.fingerprint()));
            checkbox.setHoverTooltips(new Component[] {
                    Component.translatable(blacklisted
                            ? "wildcard_pattern_reborn.ui.recipe_blacklist_remove"
                            : "wildcard_pattern_reborn.ui.recipe_blacklist_add")
            });
            row.addWidget(checkbox);

            this.recipeList.addWidget(row);
            rowY += ROW_HEIGHT;
        }
        this.recipeList.computeMax();
    }

    private void selectPreview(WildcardPreparedSnapshotManager.PreparedPatternEntry details, String fingerprint,
            String label) {
        this.selectedPreviewFingerprint = fingerprint;
        this.previewText = details == null
                ? WildcardTexts.tr("wildcard_pattern_reborn.ui.no_preview")
                : shorten(label, 48);
        displayPattern(this.previewInputGroup, this.previewOutputGroup, details);
    }

    private void toggleRecipeBlacklist(String fingerprint) {
        RecipeListEntry entry = findCurrentEntry(fingerprint);
        if (entry != null && isBlacklisted(entry)) {
            this.recipeBlacklist.removeAll(entry.details().fingerprintAliases());
        } else if (this.recipeBlacklist.contains(fingerprint)) {
            this.recipeBlacklist.remove(fingerprint);
        } else {
            this.recipeBlacklist.add(fingerprint);
        }
        this.lastSavedSignature = null;
        this.pendingDisplayedEntriesRefresh = false;
        this.pendingSaveAndPreviewRefresh = true;
    }

    private void clearRecipeBlacklist() {
        if (this.recipeBlacklist.isEmpty()) {
            return;
        }
        this.recipeBlacklist.clear();
        this.lastSavedSignature = null;
        this.pendingDisplayedEntriesRefresh = false;
        this.pendingSaveAndPreviewRefresh = true;
    }

    private RecipeListEntry selectPreviewEntry(List<RecipeListEntry> entries) {
        if (entries.isEmpty()) {
            this.selectedPreviewFingerprint = "";
            return null;
        }
        if (!this.selectedPreviewFingerprint.isBlank()) {
            for (var entry : entries) {
                if (this.selectedPreviewFingerprint.equals(entry.fingerprint())) {
                    return entry;
                }
            }
        }
        for (var entry : entries) {
            if (entry.details().hasRenderablePreview()) {
                this.selectedPreviewFingerprint = entry.fingerprint();
                return entry;
            }
        }
        RecipeListEntry fallback = entries.get(0);
        this.selectedPreviewFingerprint = fallback.fingerprint();
        return fallback;
    }

    private ItemStack buildUpdatedStack() {
        if (this.logic == null) {
            return ItemStack.EMPTY;
        }
        return this.logic.setRecipeBlacklist(this.recipeBlacklist);
    }

    public void flushPendingChanges() {
        if (this.logic == null || this.root == null) {
            return;
        }
        this.pendingSaveAndPreviewRefresh = false;
        this.pendingDisplayedEntriesRefresh = false;
        persistDraftIfDirty();
    }

    private ItemStack persistDraftIfDirty() {
        ItemStack updated = buildUpdatedStack();
        if (updated.isEmpty()) {
            return updated;
        }
        String signature = ItemStackData.saveStack(updated).toString();
        if (!signature.equals(this.lastSavedSignature)) {
            this.lastSavedSignature = signature;
            this.onSave.accept(updated);
        }
        this.logic = WildcardPatternLogic.on(updated.copy());
        return updated;
    }

    private ItemStack autoSaveIfDirty() {
        var prepared = this.preparedSnapshots.prepare(buildUpdatedStack());
        ItemStack updated = prepared.preparedStack();
        this.currentPreparedSnapshot = prepared.snapshot();
        this.lastPrepareRecomputed = prepared.recomputed();
        String signature = ItemStackData.saveStack(updated).toString();
        if (!signature.equals(this.lastSavedSignature)) {
            this.lastSavedSignature = signature;
            this.onSave.accept(updated);
        }
        this.logic = WildcardPatternLogic.on(updated.copy());
        return updated;
    }

    private void refreshPendingPreviewIfReady() {
        if (!WildcardPreparedSnapshotManager.isAsyncPending(this.currentPreparedSnapshot) || this.logic == null) {
            return;
        }

        var prepared = this.preparedSnapshots.prepare(buildUpdatedStack());
        this.currentPreparedSnapshot = prepared.snapshot();
        this.lastPrepareRecomputed = prepared.recomputed();
        if (WildcardPreparedSnapshotManager.isAsyncPending(this.currentPreparedSnapshot)) {
            return;
        }

        ItemStack updated = prepared.preparedStack();
        String signature = ItemStackData.saveStack(updated).toString();
        refreshPreview(this.currentPreparedSnapshot, signature, true);
        this.logic = WildcardPatternLogic.on(updated.copy());
    }

    private void setSearchQuery(String searchQuery) {
        String next = searchQuery == null ? "" : searchQuery;
        if (next.equals(this.searchQuery)) {
            return;
        }
        this.searchQuery = next;
        if (this.root != null && !this.pendingSaveAndPreviewRefresh) {
            refreshDisplayedEntries();
        } else {
            this.pendingDisplayedEntriesRefresh = true;
        }
    }

    private void openMainPage() {
        this.pendingOpenMainPage = true;
    }

    private void reloadCurrentRecipeBlacklist(WildcardPatternLogic logic) {
        this.recipeBlacklist.clear();
        if (logic == null) {
            return;
        }
        this.recipeBlacklist.addAll(logic.getRecipeBlacklist());
    }

    private void navigateToMainPage() {
        if (this.fancyWidget == null) {
            return;
        }
        persistStateBeforePageNavigation();
        this.fancyWidget.getSideTabsWidget().getOnTabClick().accept(this.mainTabSupplier.get());
    }

    private void persistStateBeforePageNavigation() {
        this.pendingSaveAndPreviewRefresh = false;
        this.pendingDisplayedEntriesRefresh = false;
        String signature = ItemStackData.saveStack(autoSaveIfDirty()).toString();
        this.lastPreviewSignature = signature;
        this.preparedSnapshots.recordPageNavigationHandoff(this.currentPreparedSnapshot, signature,
                this.lastPrepareRecomputed, 0L);
    }

    private void hideSideTabs() {
        if (this.fancyWidget == null) {
            return;
        }
        this.fancyWidget.getSideTabsWidget().setVisible(false);
        this.fancyWidget.getSideTabsWidget().setActive(false);
    }

    private void refreshDisplayedEntries() {
        if (this.currentPreparedSnapshot == null) {
            return;
        }
        List<RecipeListEntry> entries = displayedEntries();
        RecipeListEntry preview = selectPreviewEntry(entries);
        this.previewText = preview == null
                ? WildcardTexts.tr("wildcard_pattern_reborn.ui.no_preview")
                : shorten(preview.label(), 48);
        this.countText = Component.translatable("wildcard_pattern_reborn.ui.preview_counts",
                this.currentPreparedSnapshot.preparedPatternCount(), 0).getString()
                + (this.searchQuery.isBlank() ? ""
                        : " | " + Component.translatable("wildcard_pattern_reborn.ui.recipe_blacklist_search_count",
                                entries.size()).getString())
                + (this.recipeBlacklist.isEmpty() ? ""
                        : " | " + Component.translatable("wildcard_pattern_reborn.ui.recipe_blacklist_count",
                                this.recipeBlacklist.size()).getString());
        displayPattern(this.previewInputGroup, this.previewOutputGroup, preview == null ? null : preview.details());
        rebuildRecipeList();
    }

    private List<RecipeListEntry> displayedEntries() {
        String search = this.searchQuery == null ? "" : this.searchQuery.toLowerCase(Locale.ROOT).trim();
        var checked = new ArrayList<RecipeListEntry>();
        var unchecked = new ArrayList<RecipeListEntry>();
        for (var entry : this.currentEntries) {
            if (!search.isBlank() && !entry.searchKey().matches(search)) {
                continue;
            }
            if (isBlacklisted(entry)) {
                checked.add(entry);
            } else {
                unchecked.add(entry);
            }
        }
        checked.addAll(unchecked);
        return checked;
    }

    private RecipeListEntry findCurrentEntry(String fingerprint) {
        if (fingerprint == null || fingerprint.isBlank()) {
            return null;
        }
        for (var entry : this.currentEntries) {
            if (entry != null && entry.details().fingerprintAliases().contains(fingerprint)) {
                return entry;
            }
        }
        return null;
    }

    private boolean isBlacklisted(RecipeListEntry entry) {
        if (entry == null) {
            return false;
        }
        for (String fingerprint : entry.details().fingerprintAliases()) {
            if (this.recipeBlacklist.contains(fingerprint)) {
                return true;
            }
        }
        return false;
    }

    private ButtonWidget createActionButton(String textKey, int x, int y, int width, String tooltipKey, Runnable onClick) {
        ButtonWidget button = new ButtonWidget(x, y, width, 16,
                new GuiTextureGroup(ResourceBorderTexture.BUTTON_COMMON.copy(),
                        new TextTexture(WildcardTexts.ts(textKey)).setDropShadow(false)),
                click -> onClick.run());
        button.setHoverTooltips(new Component[] { Component.translatable(tooltipKey) });
        return button;
    }

    private void displayPattern(WidgetGroup inputGroup, WidgetGroup outputGroup,
            WildcardPreparedSnapshotManager.PreparedPatternEntry details) {
        if (details == null) {
            displayPatternSlots(inputGroup, List.of());
            displayPatternSlots(outputGroup, List.of());
            return;
        }

        displayPatternSlots(inputGroup, details.inputPreview());
        displayPatternSlots(outputGroup, details.outputPreview());
    }

    private void displayPatternSlots(WidgetGroup group, List<GenericStack> stacks) {
        group.clearAllWidgets();
        for (int index = 0; index < stacks.size(); index++) {
            int slotX = 18 * (index % 3);
            int slotY = 18 * (index / 3);
            GenericStack stack = stacks.get(index);
            AEKey key = stack.what();
            if (key instanceof AEItemKey itemKey) {
                SlotWidget slotWidget = new SlotWidget(new NaiveItemTransfer(), 0, slotX, slotY, false, false);
                if (slotWidget.getHandler() != null) {
                    slotWidget.getHandler().set(itemKey.toStack((int) Math.min(Integer.MAX_VALUE, stack.amount())));
                }
                group.addWidget(slotWidget);
                continue;
            }

            if (key instanceof AEFluidKey fluidKey) {
                FluidTank storage = new FluidTank(Integer.MAX_VALUE);
                storage.setFluid(new FluidStack(fluidKey.getFluid(),
                        (int) Math.min(Integer.MAX_VALUE, stack.amount())));
                group.addWidget(new TankWidget(storage, slotX, slotY, false, false)
                        .setBackground(GuiTextures.SLOT)
                        .setClientSideWidget());
                continue;
            }

            SlotWidget slotWidget = new SlotWidget(new NaiveItemTransfer(), 0, slotX, slotY, false, false);
            group.addWidget(slotWidget);
        }
    }

    private static String shorten(String text, int maxChars) {
        if (text == null || text.length() <= maxChars) {
            return text;
        }
        return text.substring(0, Math.max(0, maxChars - 3)) + "...";
    }

    private record RecipeListEntry(WildcardPreparedSnapshotManager.PreparedPatternEntry details, String fingerprint,
            String label,
            TextSearchSupport.SearchKey searchKey) {
    }
}
