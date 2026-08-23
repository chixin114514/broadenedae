package io.github.ydmq.broadenedae.core.universalpattern;

import com.lowdragmc.lowdraglib.gui.texture.TextTexture;
import com.lowdragmc.lowdraglib.gui.widget.ImageWidget;
import io.github.ydmq.broadenedae.core.universalpattern.WildcardPatternGuiSummary.Summary;
import net.minecraft.client.gui.screens.Screen;

public class FilteredSummaryWidget extends ImageWidget {
    private final Summary summary;
    private boolean expanded;

    public FilteredSummaryWidget(int x, int y, int width, int height, Summary summary) {
        super(x, y, width, height, () -> new TextTexture(summary.summaryText()));
        this.summary = summary;
        this.expanded = false;
        this.setHoverTooltips(summary.previewTooltipLines());
    }

    @Override
    public void updateScreen() {
        super.updateScreen();
        boolean shiftDown = Screen.hasShiftDown();
        if (shiftDown == this.expanded) {
            return;
        }

        this.expanded = shiftDown;
        this.setHoverTooltips(shiftDown ? this.summary.expandedTooltipLines() : this.summary.previewTooltipLines());
    }
}
