package io.github.ydmq.broadenedae.core.universalpattern.reborn.ui;

import appeng.api.stacks.AEFluidKey;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.GenericStack;
import com.gregtechceu.gtceu.api.gui.GuiTextures;
import com.gregtechceu.gtceu.api.gui.fancy.FancyMachineUIWidget;
import com.gregtechceu.gtceu.api.gui.fancy.IFancyUIProvider;
import com.lowdragmc.lowdraglib.gui.texture.GuiTextureGroup;
import com.lowdragmc.lowdraglib.gui.texture.ResourceBorderTexture;
import com.lowdragmc.lowdraglib.gui.texture.TextTexture;
import com.lowdragmc.lowdraglib.gui.widget.ButtonWidget;
import com.lowdragmc.lowdraglib.gui.widget.ImageWidget;
import com.lowdragmc.lowdraglib.gui.widget.SlotWidget;
import com.lowdragmc.lowdraglib.gui.widget.TankWidget;
import com.lowdragmc.lowdraglib.gui.widget.Widget;
import com.lowdragmc.lowdraglib.gui.widget.WidgetGroup;
import io.github.ydmq.broadenedae.core.nbt.ItemStackData;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;
import io.github.ydmq.broadenedae.core.universalpattern.UniversalPatternSupport;
import io.github.ydmq.broadenedae.core.universalpattern.reborn.NaiveItemTransfer;
import io.github.ydmq.broadenedae.core.universalpattern.reborn.WildcardCraftingCell;
import io.github.ydmq.broadenedae.core.universalpattern.reborn.WildcardIoComponent;
import io.github.ydmq.broadenedae.core.universalpattern.reborn.WildcardPatternLogic;
import io.github.ydmq.broadenedae.core.universalpattern.reborn.WildcardPatternMode;
import io.github.ydmq.broadenedae.core.universalpattern.reborn.WildcardRecipeBlacklistSupport;
import io.github.ydmq.broadenedae.core.universalpattern.reborn.WildcardRowConversions;
import io.github.ydmq.broadenedae.core.universalpattern.reborn.WildcardTexts;
import io.github.ydmq.broadenedae.core.universalpattern.reborn.io.AutoDirectIoComponent;
import io.github.ydmq.broadenedae.core.universalpattern.reborn.io.AutoTagIoComponent;
import io.github.ydmq.broadenedae.core.universalpattern.reborn.io.DirectItemIoComponent;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

public final class WildcardCombinedIOFancyConfigurator implements IFancyUIProvider {
    private static final int ACTION_SYNC_DRAFT_STACK = 200;
    private static final int CRAFTING_PREVIEW_DEBOUNCE_TICKS = 0;
    private static final int PAGE_WIDTH = 372;
    private static final int PAGE_HEIGHT = 206;
    private static final int PREVIEW_COUNT_Y = 26;
    private static final int PREVIEW_SLOTS_Y = 40;
    private static final int SECTION_HEADER_Y = 92;
    private static final int BUTTON_Y = 90;
    private static final int LIST_Y = 110;
    private static final int LIST_HEIGHT = 78;
    private static final int LEFT_X = 12;
    private static final int RIGHT_X = 188;
    private static final int COLUMN_WIDTH = 170;
    private static final int SECTION_BUTTON_WIDTH = 68;
    private static final int LINE_HEIGHT = 26;
    private static final int ROW_CONTENT_WIDTH = 142;
    private static final int ROW_GROUP_WIDTH = 162;
    private static final int CONVERT_X = 128;
    private static final int DELETE_X = 146;
    private static final int SCROLLBAR_WIDTH = 6;
    private static final int ACCENT = 0xFF629B92;
    private static final int ACCENT_SOFT_RING = 0x886FAAA0;
    private static final int INACTIVE_GRAY = 0xFF8E8E8E;
    private static final int TEXT_MUTED = 0xFFA0A0A0;

    private final Supplier<WildcardPatternLogic> logicSupplier;
    private final Supplier<IFancyUIProvider> recipeBlacklistPageSupplier;
    private final Consumer<ItemStack> onSave;
    private final WildcardPreparedSnapshotManager preparedSnapshots;
    private final Runnable onActivated;
    private final List<WildcardIoComponent> inputs;
    private final List<WildcardIoComponent> outputs;
    private final List<WildcardCraftingCell> craftingInputs;
    private WildcardPatternLogic logic;
    private WildcardCraftingCell craftingOutput;
    private boolean canSubstituteItems;
    private boolean canSubstituteFluids;

    private WidgetGroup root;
    private FancyMachineUIWidget fancyWidget;
    private WidgetGroup previewInputGroup;
    private WidgetGroup previewOutputGroup;
    private SelectablePhantomSlotWidget[] craftingInputWidgets;
    private SelectablePhantomSlotWidget craftingOutputWidget;
    private String lastSavedSignature;
    private String previewText = "";
    private String countText = "";
    private final List<String> recipeBlacklist;
    private String selectedPreviewFingerprint;
    private int selectedCraftingIndex;
    private String lastPreviewSignature;
    private String lastProcessingDraftSignature;
    private String lastCraftingDraftSignature;
    private String lastPersistedProcessingDraftSignature;
    private String lastPersistedCraftingDraftSignature;
    private int pendingCraftingRefreshTicks;
    private boolean craftingRefreshPending;
    private boolean pendingOpenRecipeBlacklistPage;
    private WildcardPreparedSnapshotManager.PreparedSnapshot currentPreparedSnapshot;
    private boolean lastPrepareRecomputed;
    private long lastPrepareMillis;
    private String lastClientDraftSyncSignature;

    public WildcardCombinedIOFancyConfigurator(Supplier<WildcardPatternLogic> logicSupplier,
            Consumer<ItemStack> onSave, Supplier<IFancyUIProvider> recipeBlacklistPageSupplier,
            WildcardPreparedSnapshotManager preparedSnapshots) {
        this(logicSupplier, onSave, recipeBlacklistPageSupplier, preparedSnapshots, () -> {
        });
    }

    public WildcardCombinedIOFancyConfigurator(Supplier<WildcardPatternLogic> logicSupplier,
            Consumer<ItemStack> onSave, Supplier<IFancyUIProvider> recipeBlacklistPageSupplier,
            WildcardPreparedSnapshotManager preparedSnapshots, Runnable onActivated) {
        this.logicSupplier = logicSupplier;
        this.onSave = onSave;
        this.recipeBlacklistPageSupplier = recipeBlacklistPageSupplier;
        this.preparedSnapshots = preparedSnapshots;
        this.onActivated = onActivated == null ? () -> {
        } : onActivated;
        this.inputs = new ArrayList<>();
        this.outputs = new ArrayList<>();
        this.craftingInputs = new ArrayList<>();
        this.recipeBlacklist = new ArrayList<>();
        this.selectedPreviewFingerprint = "";
        this.selectedCraftingIndex = 0;
        this.lastPreviewSignature = null;
        this.lastProcessingDraftSignature = null;
        this.lastCraftingDraftSignature = null;
        this.lastPersistedProcessingDraftSignature = null;
        this.lastPersistedCraftingDraftSignature = null;
        this.currentPreparedSnapshot = WildcardPreparedSnapshotManager.PreparedSnapshot.empty();
        this.lastPrepareRecomputed = false;
        this.lastPrepareMillis = 0L;
        this.lastClientDraftSyncSignature = null;
    }

    @Override
    public Widget createMainPage(FancyMachineUIWidget fancyWidget) {
        this.onActivated.run();
        reloadFromLogic(this.logicSupplier.get());
        this.fancyWidget = fancyWidget;
        this.root = new CombinedRootGroup();
        rebuild();
        return this.root;
    }

    /** Named root group so the JEI transfer handler can locate the owning configurator in the widget tree. */
    public final class CombinedRootGroup extends WidgetGroup {
        CombinedRootGroup() {
            super(0, 0, PAGE_WIDTH, PAGE_HEIGHT);
        }

        public WildcardCombinedIOFancyConfigurator owner() {
            return WildcardCombinedIOFancyConfigurator.this;
        }

        @Override
        public void updateScreen() {
            if (WildcardCombinedIOFancyConfigurator.this.pendingOpenRecipeBlacklistPage) {
                WildcardCombinedIOFancyConfigurator.this.pendingOpenRecipeBlacklistPage = false;
                hideSideTabs();
                navigateToRecipeBlacklistPage();
                return;
            }
            super.updateScreen();
            hideSideTabs();
            if (currentMode() == WildcardPatternMode.CRAFTING) {
                updateCraftingPreviewIfDirty();
            } else {
                updateProcessingPreviewIfDirty();
            }
            refreshPendingPreviewIfReady();
            syncClientDraftStackIfDirty();
        }

        @Override
        public void detectAndSendChanges() {
            if (WildcardCombinedIOFancyConfigurator.this.pendingOpenRecipeBlacklistPage) {
                WildcardCombinedIOFancyConfigurator.this.pendingOpenRecipeBlacklistPage = false;
                hideSideTabs();
                navigateToRecipeBlacklistPage();
                return;
            }
            super.detectAndSendChanges();
            saveDraftIfChanged();
        }

        @Override
        public void handleClientAction(int id, RegistryFriendlyByteBuf buffer) {
            if (id == ACTION_SYNC_DRAFT_STACK) {
                handleClientDraftStackSync(buffer);
                return;
            }
            super.handleClientAction(id, buffer);
        }

        private void syncClientDraftStackIfDirty() {
            if (!isRemote()) {
                return;
            }
            String draftSignature = currentDraftSignature();
            if (draftSignature.equals(WildcardCombinedIOFancyConfigurator.this.lastClientDraftSyncSignature)) {
                return;
            }
            ItemStack draftStack = buildUpdatedStack();
            WildcardCombinedIOFancyConfigurator.this.lastClientDraftSyncSignature = draftSignature;
            ItemStack payload = draftStack.copy();
            writeClientAction(ACTION_SYNC_DRAFT_STACK, buf -> ItemStack.OPTIONAL_STREAM_CODEC.encode(buf, payload));
        }
    }

    @Override
    public Component getTitle() {
        return Component.translatable("wildcard_pattern_reborn.ui.config");
    }

    @Override
    public com.lowdragmc.lowdraglib.gui.texture.IGuiTexture getTabIcon() {
        return new TextTexture(WildcardTexts.ts("wildcard_pattern_reborn.ui.edit")).setDropShadow(false);
    }

    private void reloadFromLogic(WildcardPatternLogic logic) {
        this.logic = logic;
        this.inputs.clear();
        this.inputs.addAll(logic.getInputs());
        this.outputs.clear();
        this.outputs.addAll(logic.getOutputs());
        this.craftingInputs.clear();
        this.craftingInputs.addAll(logic.getCraftingInputs());
        this.craftingOutput = logic.getCraftingOutput();
        this.canSubstituteItems = logic.canSubstituteItems();
        this.canSubstituteFluids = logic.canSubstituteFluids();
        reloadCurrentRecipeBlacklist(logic);
        this.lastSavedSignature = null;
        this.lastPreviewSignature = null;
        this.lastProcessingDraftSignature = null;
        this.lastCraftingDraftSignature = null;
        this.lastPersistedProcessingDraftSignature = null;
        this.lastPersistedCraftingDraftSignature = null;
        this.pendingCraftingRefreshTicks = 0;
        this.craftingRefreshPending = false;
        this.currentPreparedSnapshot = this.preparedSnapshots.currentSnapshot();
        this.lastPrepareRecomputed = false;
        this.lastPrepareMillis = 0L;
        this.lastClientDraftSyncSignature = null;
    }

    private void rebuild() {
        if (this.root == null) {
            return;
        }
        this.root.clearAllWidgets();
        addPreviewSection();
        if (currentMode() == WildcardPatternMode.PROCESSING) {
            addProcessingSection(LEFT_X, "wildcard_pattern_reborn.ui.input", this.inputs);
            addProcessingSection(RIGHT_X, "wildcard_pattern_reborn.ui.output", this.outputs);
        } else {
            addCraftingSection();
        }
        this.root.addWidget(new ImageWidget((PAGE_WIDTH - 80) / 2, PAGE_HEIGHT - 12, 80, 10,
                () -> new TextTexture(WildcardTexts.ts("wildcard_pattern_reborn.ui.auto_save")).setDropShadow(false)
                        .setColor(TEXT_MUTED)));
        var handoff = this.preparedSnapshots.consumePageNavigationHandoff();
        if (handoff != null) {
            this.currentPreparedSnapshot = handoff.snapshot();
            this.lastPrepareRecomputed = handoff.triggeredNewFullPrepare();
            this.lastPrepareMillis = handoff.prepareMillis();
            this.lastSavedSignature = handoff.savedSignature();
            refreshPreview(this.currentPreparedSnapshot, handoff.savedSignature(), true);
        } else {
            ItemStack updated = autoSaveIfDirty();
            String signature = signatureOf(updated);
            this.lastSavedSignature = signature;
            refreshPreview(this.currentPreparedSnapshot, signature, true);
        }
        if (currentMode() == WildcardPatternMode.CRAFTING) {
            this.lastCraftingDraftSignature = buildCraftingDraftSignature();
            this.lastPersistedCraftingDraftSignature = this.lastCraftingDraftSignature;
            this.lastProcessingDraftSignature = null;
            this.lastPersistedProcessingDraftSignature = null;
            this.pendingCraftingRefreshTicks = 0;
            this.craftingRefreshPending = false;
        } else {
            this.lastProcessingDraftSignature = buildProcessingDraftSignature();
            this.lastPersistedProcessingDraftSignature = this.lastProcessingDraftSignature;
            this.lastPersistedCraftingDraftSignature = null;
        }
    }

    private WildcardPatternMode currentMode() {
        return this.logic.getMode();
    }

    private void addPreviewSection() {
        int leftSlotsX = 32;
        int rightSlotsX = PAGE_WIDTH - leftSlotsX - 54;

        this.root.addWidget(new ImageWidget(10, 6, 236, 12,
                () -> new TextTexture(this.previewText).setDropShadow(false)
                        .setType(TextTexture.TextType.LEFT_HIDE).setWidth(236)));
        this.root.addWidget(new ButtonWidget(PAGE_WIDTH - 8 - 110, 4, 110, 16,
                new GuiTextureGroup(ResourceBorderTexture.BUTTON_COMMON.copy(),
                        new TextTexture(WildcardTexts.ts("wildcard_pattern_reborn.ui.recipe_blacklist_open"))
                                .setDropShadow(false)),
                click -> openRecipeBlacklistPage()));

        this.root.addWidget(new Widget(8, 22, PAGE_WIDTH - 16, 66).setBackground(GuiTextures.DISPLAY));
        this.root.addWidget(new ImageWidget(12, PREVIEW_COUNT_Y, PAGE_WIDTH - 24, 10,
                () -> new TextTexture(this.countText).setDropShadow(false).setColor(TEXT_MUTED)));

        this.previewInputGroup = new WidgetGroup(leftSlotsX, PREVIEW_SLOTS_Y, 54, 36);
        this.previewOutputGroup = new WidgetGroup(rightSlotsX, PREVIEW_SLOTS_Y, 54, 36);
        this.root.addWidget(this.previewInputGroup);
        this.root.addWidget(new Widget(174, 52, 24, 12)
                .setBackground(GuiTextures.PROGRESS_BAR_ARROW.getSubTexture(0.0, 0.0, 1.0, 0.5)));
        this.root.addWidget(this.previewOutputGroup);
    }

    private void refreshPreview(WildcardPreparedSnapshotManager.PreparedSnapshot snapshot, String previewSignature,
            boolean recordMainPageReady) {
        if (snapshot == null) {
            this.currentPreparedSnapshot = this.preparedSnapshots.currentSnapshot();
        } else {
            this.currentPreparedSnapshot = snapshot;
        }
        if (recordMainPageReady) {
            this.preparedSnapshots.recordMainPageReady(this.currentPreparedSnapshot);
        }

        WildcardPreparedSnapshotManager.PreparedPatternEntry preview = broadenedae$selectPreviewPattern(
                this.currentPreparedSnapshot.entries());
        this.lastPreviewSignature = previewSignature;

        this.previewText = preview == null
                ? WildcardTexts.tr("wildcard_pattern_reborn.ui.no_preview")
                : shorten(preview.label(), 36);
        this.countText = this.currentPreparedSnapshot.previewCountText()
                + (this.recipeBlacklist.isEmpty() ? ""
                        : " | " + Component.translatable("wildcard_pattern_reborn.ui.recipe_blacklist_count",
                                this.recipeBlacklist.size()).getString());
        displayPattern(this.previewInputGroup, this.previewOutputGroup, preview);
    }

    private void addProcessingSection(int baseX, String titleKey, List<WildcardIoComponent> components) {
        int buttonsX = baseX + COLUMN_WIDTH - (SECTION_BUTTON_WIDTH * 2) - 6;
        this.root.addWidget(new ImageWidget(baseX + 2, SECTION_HEADER_Y + 1, 60, 10,
                () -> new TextTexture(WildcardTexts.ts(titleKey)).setDropShadow(false)));
        this.root.addWidget(createSectionButton("wildcard_pattern_reborn.ui.single_short", buttonsX, BUTTON_Y,
                click -> addProcessingComponent(components, AutoDirectIoComponent.empty())));
        this.root.addWidget(createSectionButton("wildcard_pattern_reborn.ui.tag_short",
                buttonsX + SECTION_BUTTON_WIDTH + 6, BUTTON_Y,
                click -> addProcessingComponent(components, AutoTagIoComponent.empty())));

        this.root.addWidget(new Widget(baseX - 2, LIST_Y - 2, COLUMN_WIDTH + 4, LIST_HEIGHT + 4)
                .setBackground(GuiTextures.DISPLAY));

        var scroll = new com.lowdragmc.lowdraglib.gui.widget.DraggableScrollableWidgetGroup(baseX, LIST_Y, COLUMN_WIDTH,
                LIST_HEIGHT)
                .setScrollable(true)
                .setDraggable(false)
                .setUseScissor(true)
                .setYScrollBarWidth(SCROLLBAR_WIDTH)
                .setScrollWheelDirection(
                        com.lowdragmc.lowdraglib.gui.widget.DraggableScrollableWidgetGroup.ScrollWheelDirection.VERTICAL)
                .setYBarStyle(
                        ResourceBorderTexture.BUTTON_COMMON.copy().setColor(0x22FFFFFF),
                        ResourceBorderTexture.BUTTON_COMMON.copy().setColor(INACTIVE_GRAY));
        this.root.addWidget(scroll);

        for (int index = 0; index < components.size(); index++) {
            WildcardIoComponent component = components.get(index);
            final WildcardIoComponent target = component;
            String section = components == this.inputs ? "input" : "output";
            component.prepareUiLineSyncToken(processingSyncToken(section, index, component));
            int rowY = index * LINE_HEIGHT;
            WidgetGroup row = new WidgetGroup(0, rowY, ROW_GROUP_WIDTH, 20);
            row.addWidget(new Widget(0, 0, ROW_GROUP_WIDTH, 20)
                    .setBackground(ResourceBorderTexture.BUTTON_COMMON.copy().setColor(0x16FFFFFF)));
            WidgetGroup content = new WidgetGroup(0, 0, ROW_CONTENT_WIDTH, 20);
            component.createUiLine(content);
            row.addWidget(content);
            if (WildcardRowConversions.convert(target) != null) { // 仅活类型行可转换；legacy 行不显示
                row.addWidget(createConvertButton(CONVERT_X, 2, components, target));
            }
            row.addWidget(createDeleteButton(DELETE_X, 2, () -> removeProcessingComponent(components, target)));
            scroll.addWidget(row);
        }
        scroll.computeMax();
    }

    private void addProcessingComponent(List<WildcardIoComponent> components, WildcardIoComponent component) {
        persistProcessingBeforeStructureChange();
        components.add(component);
        afterProcessingStructureChange();
    }

    private void removeProcessingComponent(List<WildcardIoComponent> components, WildcardIoComponent target) {
        persistProcessingBeforeStructureChange();
        if (!components.remove(target)) {
            return;
        }
        afterProcessingStructureChange();
    }

    private void persistProcessingBeforeStructureChange() {
        if (this.logic == null || this.root == null || currentMode() != WildcardPatternMode.PROCESSING) {
            return;
        }
        persistDraftIfDirty();
    }

    private void afterProcessingStructureChange() {
        this.lastProcessingDraftSignature = null;
        this.lastPersistedProcessingDraftSignature = null;
        this.lastClientDraftSyncSignature = null;
        this.selectedPreviewFingerprint = "";
        rebuild();
    }

    public boolean isProcessingMode() {
        return this.logic != null && currentMode() == WildcardPatternMode.PROCESSING;
    }

    /**
     * Replaces the processing input/output rows with JEI-transferred generalized rows. Runs on the
     * client-side configurator; the existing ACTION_SYNC_DRAFT_STACK channel converges the server.
     */
    public void applyJeiGeneralizedRows(List<WildcardIoComponent> newInputs, List<WildcardIoComponent> newOutputs) {
        if (this.root == null || !isProcessingMode()) {
            return;
        }
        persistProcessingBeforeStructureChange();
        this.inputs.clear();
        this.inputs.addAll(newInputs);
        this.outputs.clear();
        this.outputs.addAll(newOutputs);
        afterProcessingStructureChange();
    }

    private static String processingSyncToken(String section, int index, WildcardIoComponent component) {
        String identity = component == null ? "null" : component.draftIdentity();
        String type = component == null ? "null" : component.typeId();
        return "processing:" + section + ":" + index + ":" + type + ":" + Integer.toHexString(identity.hashCode());
    }

    private void addCraftingSection() {
        this.root.addWidget(new ImageWidget(28, SECTION_HEADER_Y, 40, 10,
                () -> new TextTexture(WildcardTexts.ts("wildcard_pattern_reborn.ui.input")).setDropShadow(false)));
        this.root.addWidget(new ImageWidget(228, SECTION_HEADER_Y, 40, 10,
                () -> new TextTexture(WildcardTexts.ts("wildcard_pattern_reborn.ui.output")).setDropShadow(false)));

        int inputGridX = 28;
        int inputGridY = BUTTON_Y;
        this.craftingInputWidgets = new SelectablePhantomSlotWidget[9];
        for (int i = 0; i < 9; i++) {
            int cellX = inputGridX + (i % 3) * 20;
            int cellY = inputGridY + (i / 3) * 20;
            addCraftingSlot(cellX, cellY, i, false);
        }

        int outputX = 244;
        int outputY = inputGridY + 20;
        addCraftingSlot(outputX, outputY, 9, true);

        this.root.addWidget(new ImageWidget(108, BUTTON_Y + 20, 54, 12,
                () -> new TextTexture(selectedCraftingLabel()).setDropShadow(false)));
        this.root.addWidget(createSectionButton("wildcard_pattern_reborn.ui.single_short", 108, BUTTON_Y + 36,
                click -> {
                    applyCraftingCellMode(false);
                    rebuild();
                }));
        this.root.addWidget(createSectionButton("wildcard_pattern_reborn.ui.tag_short", 108 + SECTION_BUTTON_WIDTH + 6,
                BUTTON_Y + 36, click -> {
                    applyCraftingCellMode(true);
                    rebuild();
                }));

        this.root.addWidget(createToggleButton(108, BUTTON_Y + 58, 78,
                "wildcard_pattern_reborn.ui.sub_items", this.canSubstituteItems, value -> {
                    this.canSubstituteItems = value;
                    rebuild();
                }));
        this.root.addWidget(createToggleButton(194, BUTTON_Y + 58, 78,
                "wildcard_pattern_reborn.ui.sub_fluids", this.canSubstituteFluids, value -> {
                    this.canSubstituteFluids = value;
                    rebuild();
                }));

    }

    private void addCraftingSlot(int x, int y, int selectionIndex, boolean outputSlot) {
        this.root.addWidget(new ImageWidget(x - 1, y - 1, 20, 20,
                () -> this.selectedCraftingIndex == selectionIndex
                        ? new GuiTextureGroup(GuiTextures.SLOT,
                                ResourceBorderTexture.BUTTON_COMMON.copy().setColor(ACCENT_SOFT_RING))
                        : GuiTextures.SLOT));
        ItemStack initial = outputSlot ? this.craftingOutput.sample() : this.craftingInputs.get(selectionIndex).sample();
        var widget = new SelectablePhantomSlotWidget(new NaiveItemTransfer(), 0, x, y, selectionIndex,
                idx -> this.selectedCraftingIndex = idx);
        widget.setSyncToken(craftingSyncToken(outputSlot, selectionIndex, initial));
        Slot handler = widget.getHandler();
        if (handler != null && !initial.isEmpty()) {
            handler.set(initial.copy());
        }
        this.root.addWidget(widget);
        if (outputSlot) {
            this.craftingOutputWidget = widget;
        } else {
            this.craftingInputWidgets[selectionIndex] = widget;
        }
    }

    private static String craftingSyncToken(boolean outputSlot, int selectionIndex, ItemStack initial) {
        String section = outputSlot ? "output" : "input";
        int slot = outputSlot ? 9 : selectionIndex;
        return "crafting:" + section + ":" + slot + ":" + Integer.toHexString(stackDraftIdentity(initial).hashCode());
    }

    private ButtonWidget createToggleButton(int x, int y, int width, String key, boolean active,
            java.util.function.Consumer<Boolean> onToggle) {
        int color = active ? ACCENT : INACTIVE_GRAY;
        return new ButtonWidget(x, y, width, 16,
                new GuiTextureGroup(ResourceBorderTexture.BUTTON_COMMON.copy().setColor(color),
                        new TextTexture(() -> WildcardTexts.tr(key) + ":" + WildcardTexts.tr(active
                                ? "wildcard_pattern_reborn.ui.yes"
                                : "wildcard_pattern_reborn.ui.no")).setDropShadow(false)),
                click -> onToggle.accept(!active));
    }

    private void applyCraftingCellMode(boolean tagMode) {
        if (this.selectedCraftingIndex >= 9) {
            this.craftingOutput.setTagMode(tagMode);
            return;
        }
        this.craftingInputs.get(this.selectedCraftingIndex).setTagMode(tagMode);
    }

    private String selectedCraftingLabel() {
        if (this.selectedCraftingIndex >= 9) {
            return WildcardTexts.tr("wildcard_pattern_reborn.ui.selected_output");
        }
        return WildcardTexts.tr("wildcard_pattern_reborn.ui.selected_input") + " " + (this.selectedCraftingIndex + 1);
    }

    private void reloadCurrentRecipeBlacklist(WildcardPatternLogic logic) {
        this.recipeBlacklist.clear();
        if (logic == null) {
            return;
        }
        this.recipeBlacklist.addAll(logic.getRecipeBlacklist());
    }

    private ItemStack saveCurrentRecipeBlacklist(ItemStack updated) {
        if (updated == null || updated.isEmpty()) {
            return updated;
        }
        WildcardPatternLogic updatedLogic = WildcardPatternLogic.on(updated);
        return updatedLogic.setRecipeBlacklist(this.recipeBlacklist);
    }

    private ButtonWidget createSectionButton(String textKey, int x, int y,
            Consumer<com.lowdragmc.lowdraglib.gui.util.ClickData> onClick) {
        return new ButtonWidget(x, y, SECTION_BUTTON_WIDTH, 16,
                new GuiTextureGroup(ResourceBorderTexture.BUTTON_COMMON.copy(),
                        new TextTexture(WildcardTexts.ts(textKey)).setDropShadow(false)),
                onClick);
    }

    private ButtonWidget createDeleteButton(int x, int y, Runnable onDelete) {
        ButtonWidget button = new ButtonWidget(x, y, 14, 16, click -> onDelete.run());
        button.setBackground(new com.lowdragmc.lowdraglib.gui.texture.IGuiTexture[] { GuiTextures.BUTTON,
                GuiTextures.CLOSE_ICON });
        button.setHoverTooltips(new Component[] { Component.translatable("wildcard_pattern_reborn.ui.delete") });
        return button;
    }

    private ButtonWidget createConvertButton(int x, int y, List<WildcardIoComponent> components,
            WildcardIoComponent target) {
        ButtonWidget button = new ButtonWidget(x, y, 14, 16, click -> convertProcessingComponent(components, target));
        button.setBackground(new com.lowdragmc.lowdraglib.gui.texture.IGuiTexture[] { GuiTextures.BUTTON,
                new TextTexture(WildcardTexts.ts("wildcard_pattern_reborn.ui.convert_short")).setDropShadow(false) });
        button.setHoverTooltips(new Component[] { Component.translatable(
                target instanceof AutoTagIoComponent
                        ? "wildcard_pattern_reborn.ui.convert_to_single"
                        : "wildcard_pattern_reborn.ui.convert_to_tag") });
        return button;
    }

    private void convertProcessingComponent(List<WildcardIoComponent> components, WildcardIoComponent target) {
        persistProcessingBeforeStructureChange();
        int index = components.indexOf(target);
        if (index < 0) {
            return;
        }
        WildcardIoComponent converted = WildcardRowConversions.convert(components.get(index));
        if (converted == null) {
            return;
        }
        components.set(index, converted);
        afterProcessingStructureChange();
    }

    private ItemStack buildUpdatedStack() {
        return currentMode() == WildcardPatternMode.CRAFTING
                ? buildUpdatedCraftingStack()
                : buildUpdatedProcessingStack();
    }

    private ItemStack buildUpdatedProcessingStack() {
        var savedInputs = new ArrayList<>(this.inputs);
        var savedOutputs = new ArrayList<>(this.outputs);
        savedInputs.forEach(WildcardIoComponent::onSave);
        savedOutputs.forEach(WildcardIoComponent::onSave);
        ItemStack updated = this.logic.stack();
        updated = WildcardPatternLogic.on(updated).setInputs(savedInputs);
        updated = WildcardPatternLogic.on(updated).setOutputs(savedOutputs);
        return saveCurrentRecipeBlacklist(updated);
    }

    private ItemStack buildUpdatedCraftingStack() {
        for (int i = 0; i < 9; i++) {
            SelectablePhantomSlotWidget widget = this.craftingInputWidgets == null ? null : this.craftingInputWidgets[i];
            if (widget == null || widget.getHandler() == null) {
                continue;
            }
            ItemStack stack = widget.getHandler().getItem();
            this.craftingInputs.get(i).setSample(stack == null ? ItemStack.EMPTY : stack.copy());
        }
        if (this.craftingOutputWidget != null && this.craftingOutputWidget.getHandler() != null) {
            ItemStack stack = this.craftingOutputWidget.getHandler().getItem();
            this.craftingOutput.setSample(stack == null ? ItemStack.EMPTY : stack.copy());
        }

        ItemStack updated = this.logic.stack();
        updated = WildcardPatternLogic.on(updated).setCraftingInputs(this.craftingInputs);
        updated = WildcardPatternLogic.on(updated).setCraftingOutput(this.craftingOutput);
        updated = WildcardPatternLogic.on(updated).setCanSubstituteItems(this.canSubstituteItems);
        updated = WildcardPatternLogic.on(updated).setCanSubstituteFluids(this.canSubstituteFluids);
        updated = saveCurrentRecipeBlacklist(updated);
        return updated;
    }

    private void displayPattern(WidgetGroup inputGroup, WidgetGroup outputGroup,
            WildcardPreparedSnapshotManager.PreparedPatternEntry entry) {
        if (entry == null) {
            displayPatternSlots(inputGroup, List.of());
            displayPatternSlots(outputGroup, List.of());
            return;
        }

        displayPatternSlots(inputGroup, entry.inputPreview());
        displayPatternSlots(outputGroup, entry.outputPreview());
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
                slotWidget.setBackgroundTexture(GuiTextures.SLOT);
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
            slotWidget.setBackgroundTexture(GuiTextures.SLOT);
            group.addWidget(slotWidget);
        }
    }

    private static String shorten(String text, int maxChars) {
        if (text == null || text.length() <= maxChars) {
            return text;
        }
        return text.substring(0, Math.max(0, maxChars - 3)) + "...";
    }

    private WildcardPreparedSnapshotManager.PreparedPatternEntry broadenedae$selectPreviewPattern(
            List<WildcardPreparedSnapshotManager.PreparedPatternEntry> visiblePatterns) {
        if (visiblePatterns == null || visiblePatterns.isEmpty()) {
            this.selectedPreviewFingerprint = "";
            return null;
        }

        if (!this.selectedPreviewFingerprint.isBlank()) {
            for (var candidate : visiblePatterns) {
                if (this.selectedPreviewFingerprint.equals(candidate.fingerprint())) {
                    return candidate;
                }
            }
        }

        for (var candidate : visiblePatterns) {
            if (candidate.fingerprintAliases().stream().anyMatch(this.recipeBlacklist::contains)) {
                continue;
            }
            if (candidate.hasRenderablePreview()) {
                this.selectedPreviewFingerprint = candidate.fingerprint();
                return candidate;
            }
        }

        var fallback = visiblePatterns.get(0);
        this.selectedPreviewFingerprint = fallback.fingerprint();
        return fallback;
    }

    public void flushPendingChanges() {
        if (this.logic == null || this.root == null) {
            return;
        }
        rememberPersistedDraftSignature();
        ItemStack updated = persistDraftIfDirty();
        this.lastPreviewSignature = signatureOf(updated);
        this.pendingCraftingRefreshTicks = 0;
        this.craftingRefreshPending = false;
    }

    private void saveDraftIfChanged() {
        if (this.logic == null || this.root == null) {
            return;
        }
        if (currentMode() == WildcardPatternMode.CRAFTING) {
            String draftSignature = buildCraftingDraftSignature();
            if (draftSignature.equals(this.lastPersistedCraftingDraftSignature)) {
                return;
            }
            this.lastPersistedCraftingDraftSignature = draftSignature;
            this.pendingCraftingRefreshTicks = 0;
            this.craftingRefreshPending = false;
        } else {
            String draftSignature = buildProcessingDraftSignature();
            if (draftSignature.equals(this.lastPersistedProcessingDraftSignature)) {
                return;
            }
            this.lastPersistedProcessingDraftSignature = draftSignature;
        }
        persistDraftIfDirty();
    }

    private void rememberPersistedDraftSignature() {
        if (currentMode() == WildcardPatternMode.CRAFTING) {
            this.lastPersistedCraftingDraftSignature = buildCraftingDraftSignature();
        } else {
            this.lastPersistedProcessingDraftSignature = buildProcessingDraftSignature();
        }
    }

    private ItemStack persistDraftIfDirty() {
        ItemStack updated = buildUpdatedStack();
        String signature = signatureOf(updated);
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
        this.lastPrepareMillis = prepared.prepareMillis();
        String signature = signatureOf(updated);
        if (!signature.equals(this.lastSavedSignature)) {
            this.lastSavedSignature = signature;
            this.onSave.accept(updated);
        }
        this.logic = WildcardPatternLogic.on(updated.copy());
        return updated;
    }

    private void updateCraftingPreviewIfDirty() {
        String draftSignature = buildCraftingDraftSignature();
        if (!draftSignature.equals(this.lastCraftingDraftSignature)) {
            this.lastCraftingDraftSignature = draftSignature;
            this.pendingCraftingRefreshTicks = CRAFTING_PREVIEW_DEBOUNCE_TICKS;
            this.craftingRefreshPending = true;
        }
        if (this.craftingRefreshPending
                && WildcardPreparedSnapshotManager.isAsyncPending(this.currentPreparedSnapshot)) {
            return;
        }
        if (!this.craftingRefreshPending) {
            return;
        }
        if (this.pendingCraftingRefreshTicks > 0) {
            this.pendingCraftingRefreshTicks--;
            return;
        }

        ItemStack updated = autoSaveIfDirty();
        String signature = signatureOf(updated);
        if (!signature.equals(this.lastPreviewSignature)) {
            refreshPreview(this.currentPreparedSnapshot, signature, true);
        }
        if (WildcardPreparedSnapshotManager.isAsyncPending(this.currentPreparedSnapshot)) {
            return;
        }
        this.preparedSnapshots.recordCraftingDraftChange(draftSignature, this.lastPrepareRecomputed, this.lastPrepareMillis);
        this.craftingRefreshPending = false;
    }

    private void updateProcessingPreviewIfDirty() {
        String draftSignature = buildProcessingDraftSignature();
        if (draftSignature.equals(this.lastProcessingDraftSignature)) {
            return;
        }

        this.lastProcessingDraftSignature = draftSignature;
        ItemStack updated = autoSaveIfDirty();
        String signature = signatureOf(updated);
        if (!signature.equals(this.lastPreviewSignature)) {
            refreshPreview(this.currentPreparedSnapshot, signature, true);
        }
    }

    private void handleClientDraftStackSync(RegistryFriendlyByteBuf buffer) {
        ItemStack synced;
        try {
            synced = ItemStack.OPTIONAL_STREAM_CODEC.decode(buffer);
        } catch (RuntimeException ignored) {
            return;
        }
        if (synced.isEmpty() || !UniversalPatternSupport.isWildcardPattern(synced)) {
            return;
        }
        if (this.logic != null && !this.logic.stack().isEmpty()
                && this.logic.stack().getItem() != synced.getItem()) {
            return;
        }

        applySyncedDraftStack(synced.copy());
    }

    private void applySyncedDraftStack(ItemStack synced) {
        this.logic = WildcardPatternLogic.on(synced.copy());
        this.inputs.clear();
        this.inputs.addAll(this.logic.getInputs());
        this.outputs.clear();
        this.outputs.addAll(this.logic.getOutputs());
        this.craftingInputs.clear();
        this.craftingInputs.addAll(this.logic.getCraftingInputs());
        this.craftingOutput = this.logic.getCraftingOutput();
        this.canSubstituteItems = this.logic.canSubstituteItems();
        this.canSubstituteFluids = this.logic.canSubstituteFluids();
        reloadCurrentRecipeBlacklist(this.logic);

        var prepared = this.preparedSnapshots.prepare(synced);
        this.currentPreparedSnapshot = prepared.snapshot();
        this.lastPrepareRecomputed = prepared.recomputed();
        this.lastPrepareMillis = prepared.prepareMillis();
        this.lastSavedSignature = signatureOf(prepared.preparedStack());
        this.lastPreviewSignature = this.lastSavedSignature;
        rememberPersistedDraftSignature();
        this.onSave.accept(prepared.preparedStack());
    }

    private void refreshPendingPreviewIfReady() {
        if (!WildcardPreparedSnapshotManager.isAsyncPending(this.currentPreparedSnapshot) || this.logic == null) {
            return;
        }

        var prepared = this.preparedSnapshots.prepare(this.logic.stack());
        this.currentPreparedSnapshot = prepared.snapshot();
        this.lastPrepareRecomputed = prepared.recomputed();
        this.lastPrepareMillis = prepared.prepareMillis();
        if (WildcardPreparedSnapshotManager.isAsyncPending(this.currentPreparedSnapshot)) {
            return;
        }

        String signature = signatureOf(prepared.preparedStack());
        refreshPreview(this.currentPreparedSnapshot, signature, true);
    }

    private String buildProcessingDraftSignature() {
        var builder = new StringBuilder(256);
        builder.append(currentMode().name())
                .append('|').append(this.recipeBlacklist.hashCode())
                .append('|').append(this.inputs.size())
                .append('|').append(this.outputs.size());
        for (WildcardIoComponent input : this.inputs) {
            builder.append('|').append(componentDraftIdentity(input));
        }
        builder.append('|');
        for (WildcardIoComponent output : this.outputs) {
            builder.append('|').append(componentDraftIdentity(output));
        }
        return builder.toString();
    }

    private String currentDraftSignature() {
        return currentMode() == WildcardPatternMode.CRAFTING
                ? buildCraftingDraftSignature()
                : buildProcessingDraftSignature();
    }

    private String buildCraftingDraftSignature() {
        var builder = new StringBuilder(256);
        builder.append(currentMode().name())
                .append('|').append(this.canSubstituteItems)
                .append('|').append(this.canSubstituteFluids)
                .append('|').append(this.recipeBlacklist.hashCode());
        for (int i = 0; i < 9; i++) {
            WildcardCraftingCell cell = this.craftingInputs.get(i);
            builder.append('|')
                    .append(cell.tagMode() ? 'T' : 'S')
                    .append(':')
                    .append(stackDraftIdentity(currentCraftingSample(i)));
        }
        builder.append('|')
                .append(this.craftingOutput.tagMode() ? 'T' : 'S')
                .append(':')
                .append(stackDraftIdentity(currentCraftingOutputSample()));
        return builder.toString();
    }

    private ItemStack currentCraftingSample(int slot) {
        SelectablePhantomSlotWidget widget = this.craftingInputWidgets == null ? null : this.craftingInputWidgets[slot];
        Slot handler = widget == null ? null : widget.getHandler();
        if (handler == null) {
            return this.craftingInputs.get(slot).sample();
        }
        ItemStack item = handler.getItem();
        return item == null || item.isEmpty() ? ItemStack.EMPTY : item.copyWithCount(1);
    }

    private ItemStack currentCraftingOutputSample() {
        Slot handler = this.craftingOutputWidget == null ? null : this.craftingOutputWidget.getHandler();
        if (handler == null) {
            return this.craftingOutput.sample();
        }
        ItemStack item = handler.getItem();
        return item == null || item.isEmpty() ? ItemStack.EMPTY : item.copyWithCount(1);
    }

    private static String stackDraftIdentity(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return "empty";
        }

        var builder = new StringBuilder();
        builder.append(BuiltInRegistries.ITEM.getKey(stack.getItem()));
        CompoundTag tag = ItemStackData.readOrNull(stack);
        if (tag != null && !tag.isEmpty()) {
            builder.append('#').append(tag.hashCode());
        }
        return builder.toString();
    }

    private static String componentDraftIdentity(WildcardIoComponent component) {
        if (component == null) {
            return "null";
        }
        return component.draftIdentity();
    }

    /**
     * Signature used to detect whether the working pattern stack actually changed since the last persist.
     *
     * <p>This is invoked from {@code detectAndSendChanges} on every server tick that the wildcard GUI is open,
     * and the previous implementation called {@code stack.save(new CompoundTag()).toString()} which serialises
     * the entire NBT tree through the SNBT printer (visiting every nested tag, formatting keys, escaping
     * strings). Replacing that with the underlying NBT structural hash keeps the change-detection cheap while
     * still catching every meaningful mutation; the savings are measurable on the GUI tick hot path.
     */
    private static String signatureOf(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return "empty";
        }
        CompoundTag tag = ItemStackData.readOrNull(stack);
        if (tag == null || tag.isEmpty()) {
            return BuiltInRegistries.ITEM.getKey(stack.getItem()) + "#" + stack.getCount();
        }
        return BuiltInRegistries.ITEM.getKey(stack.getItem()) + "#" + stack.getCount() + "#" + tag.hashCode();
    }

    private void openRecipeBlacklistPage() {
        this.pendingOpenRecipeBlacklistPage = true;
    }

    private void navigateToRecipeBlacklistPage() {
        if (this.fancyWidget == null) {
            return;
        }
        persistStateBeforePageNavigation();
        this.fancyWidget.getSideTabsWidget().getOnTabClick().accept(this.recipeBlacklistPageSupplier.get());
    }

    private void persistStateBeforePageNavigation() {
        if (currentMode() == WildcardPatternMode.CRAFTING) {
            String draftSignature = buildCraftingDraftSignature();
            this.lastCraftingDraftSignature = draftSignature;
            ItemStack updated = autoSaveIfDirty();
            this.preparedSnapshots.recordCraftingDraftChange(draftSignature, this.lastPrepareRecomputed, this.lastPrepareMillis);
            String signature = signatureOf(updated);
            this.lastPreviewSignature = signature;
            this.preparedSnapshots.recordPageNavigationHandoff(this.currentPreparedSnapshot, signature,
                    this.lastPrepareRecomputed, this.lastPrepareMillis);
            this.pendingCraftingRefreshTicks = 0;
            this.craftingRefreshPending = false;
            return;
        }
        String signature = signatureOf(autoSaveIfDirty());
        this.lastProcessingDraftSignature = buildProcessingDraftSignature();
        this.lastPreviewSignature = signature;
        this.preparedSnapshots.recordPageNavigationHandoff(this.currentPreparedSnapshot, signature,
                this.lastPrepareRecomputed, this.lastPrepareMillis);
    }

    private void hideSideTabs() {
        if (this.fancyWidget == null) {
            return;
        }
        this.fancyWidget.getSideTabsWidget().setVisible(false);
        this.fancyWidget.getSideTabsWidget().setActive(false);
    }
}
