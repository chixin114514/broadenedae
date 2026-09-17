package io.github.ydmq.broadenedae.core.universalpattern.reborn.ui;

import appeng.api.crafting.IPatternDetails;
import appeng.api.crafting.IPatternDetails.IInput;
import appeng.api.stacks.AEFluidKey;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.GenericStack;
import com.gregtechceu.gtceu.api.gui.GuiTextures;
import com.lowdragmc.lowdraglib.gui.texture.IGuiTexture;
import com.lowdragmc.lowdraglib.gui.texture.TextTexture;
import com.lowdragmc.lowdraglib.gui.widget.ImageWidget;
import com.lowdragmc.lowdraglib.gui.widget.SlotWidget;
import com.lowdragmc.lowdraglib.gui.widget.TankWidget;
import com.lowdragmc.lowdraglib.gui.widget.Widget;
import com.lowdragmc.lowdraglib.gui.widget.WidgetGroup;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;
import io.github.ydmq.broadenedae.core.universalpattern.FilteredSummaryWidget;
import io.github.ydmq.broadenedae.core.universalpattern.UniversalPatternSupport;
import io.github.ydmq.broadenedae.core.universalpattern.WildcardPatternCompileService;
import io.github.ydmq.broadenedae.core.universalpattern.WildcardPatternGuiSummary;
import io.github.ydmq.broadenedae.core.universalpattern.WildcardPatternGuiSummary.Summary;
import io.github.ydmq.broadenedae.core.universalpattern.WildcardPatternPreviewHelper;
import io.github.ydmq.broadenedae.core.universalpattern.reborn.NaiveItemTransfer;
import io.github.ydmq.broadenedae.core.universalpattern.reborn.WildcardPatternLogic;
import io.github.ydmq.broadenedae.core.universalpattern.reborn.WildcardTexts;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Stream;
import net.minecraft.world.level.Level;

public final class WildcardIndexPage extends WidgetGroup {
    private final WildcardPatternLogic logic;
    private final Level level;
    private final WidgetGroup inputGroup;
    private final WidgetGroup outputGroup;
    private final ImageWidget inputLabelWidget;
    private final ImageWidget outputLabelWidget;
    private final ImageWidget titleWidget;
    private final ImageWidget countWidget;
    private FilteredSummaryWidget summaryWidget;
    private String previewText = "";
    private String countText = "";
    private int tick;

    public WildcardIndexPage(WildcardPatternLogic logic, Level level, int x, int y, int width, int height) {
        super(x, y, width, height);
        this.logic = logic;
        this.level = level;
        int leftSlotsX = Math.max(18, width / 2 - 78);
        int rightSlotsX = width - leftSlotsX - 54;
        this.titleWidget = new ImageWidget(6, 4, width - 12, 12, this::titleTexture);
        this.countWidget = new ImageWidget(6, 18, width - 12, 10, this::countTexture);
        this.inputLabelWidget = new ImageWidget(leftSlotsX + 9, 30, 36, 10,
                () -> new TextTexture(WildcardTexts.ts("wildcard_pattern_reborn.ui.input")).setDropShadow(false));
        this.outputLabelWidget = new ImageWidget(rightSlotsX + 9, 30, 36, 10,
                () -> new TextTexture(WildcardTexts.ts("wildcard_pattern_reborn.ui.output")).setDropShadow(false));
        this.inputGroup = new WidgetGroup(leftSlotsX, 42, 54, 36);
        this.outputGroup = new WidgetGroup(rightSlotsX, 42, 54, 36);

        Widget arrow = new Widget((width - 15) / 2, 55, 15, 10)
                .setBackground(GuiTextures.PROGRESS_BAR_ARROW.getSubTexture(0.0, 0.0, 1.0, 0.5));

        addWidget(this.titleWidget);
        addWidget(this.countWidget);
        addWidget(this.inputLabelWidget);
        addWidget(this.outputLabelWidget);
        addWidget(this.inputGroup);
        addWidget(arrow);
        addWidget(this.outputGroup);
        refreshPreview();
    }

    @Override
    public void updateScreen() {
        super.updateScreen();
        this.tick++;
        if (this.tick % 20 == 0) {
            refreshPreview();
        }
    }

    private void refreshPreview() {
        WildcardPatternCompileService.pump(this.level, 250_000L);
        var compiled = WildcardPatternCompileService.getOrQueue(this.level, this.logic.stack(),
                UniversalPatternSupport.shouldKeepByProduct(false), true, "index", this, null);
        List<IPatternDetails> visiblePatterns = compiled == null ? List.of() : compiled.visiblePatterns();
        Summary summary = new Summary(compiled == null ? 0 : compiled.rawPatterns().size(),
                List.copyOf(visiblePatterns), List.of());
        IPatternDetails preview = WildcardPatternPreviewHelper.selectPreviewPattern(visiblePatterns, this.level);

        this.previewText = preview == null
                ? WildcardTexts.tr("wildcard_pattern_reborn.ui.no_preview")
                : WildcardPatternGuiSummary.describe(preview);
        this.countText = summary.availableText();
        displayPattern(preview);

        if (this.summaryWidget != null) {
            removeWidget(this.summaryWidget);
        }
        if (summary.hasRemovedPatterns()) {
            this.summaryWidget = new FilteredSummaryWidget(6, 84, getSizeWidth() - 12, 12, summary);
            addWidget(this.summaryWidget);
        } else {
            this.summaryWidget = null;
        }
    }

    private IGuiTexture titleTexture() {
        return new TextTexture(this.previewText).setDropShadow(false);
    }

    private IGuiTexture countTexture() {
        return new TextTexture(this.countText).setDropShadow(false);
    }

    private void displayPattern(IPatternDetails details) {
        if (details == null) {
            displayPatternSlots(this.inputGroup, Stream.of());
            displayPatternSlots(this.outputGroup, Stream.of());
            return;
        }

        displayPatternSlots(this.inputGroup, Arrays.stream(details.getInputs()).map(WildcardIndexPage::toInputStack));
        displayPatternSlots(this.outputGroup, details.getOutputs().stream());
    }

    private void displayPatternSlots(WidgetGroup group, Stream<GenericStack> stacks) {
        group.clearAllWidgets();
        var iterator = stacks.iterator();
        for (int row = 0; row < 2; row++) {
            for (int column = 0; column < 3; column++) {
                int slotX = 18 * column;
                int slotY = 18 * row;
                if (!iterator.hasNext()) {
                    group.addWidget(new SlotWidget(new NaiveItemTransfer(), 0, slotX, slotY, false, false));
                    continue;
                }

                GenericStack stack = iterator.next();
                if (stack == null || stack.what() == null || stack.amount() <= 0) {
                    group.addWidget(new SlotWidget(new NaiveItemTransfer(), 0, slotX, slotY, false, false));
                    continue;
                }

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

                group.addWidget(new SlotWidget(new NaiveItemTransfer(), 0, slotX, slotY, false, false));
            }
        }
    }

    private static GenericStack toInputStack(IInput input) {
        if (input == null || input.getPossibleInputs().length == 0 || input.getPossibleInputs()[0] == null) {
            return null;
        }
        GenericStack template = input.getPossibleInputs()[0];
        return new GenericStack(template.what(), template.amount() * input.getMultiplier());
    }
}
