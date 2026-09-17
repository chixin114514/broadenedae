package io.github.ydmq.broadenedae.core.universalpattern.reborn.ui;

import com.lowdragmc.lowdraglib.gui.widget.WidgetGroup;
import io.github.ydmq.broadenedae.core.universalpattern.reborn.WildcardUiComponent;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;

public class WildcardComponentListGroup<L extends WildcardUiComponent> extends WidgetGroup {
    private static final int LINE_HEIGHT = 26;
    private static final int MAX_COMPONENTS = 6;
    private static final int DEFAULT_LINE_WIDTH = 118;

    private final ArrayList<L> components;
    private BiConsumer<Integer, WidgetGroup> lineStyle;

    public WildcardComponentListGroup(List<L> initialComponents, int x, int y, int width) {
        super(x, y, width, 0);
        int limit = Math.min(MAX_COMPONENTS, initialComponents.size());
        this.components = new ArrayList<>(initialComponents.subList(0, limit));
        refresh();
    }

    public void setLineStyle(BiConsumer<Integer, WidgetGroup> lineStyle) {
        this.lineStyle = lineStyle;
        refresh();
    }

    public void addComponent(L component) {
        if (this.components.size() >= MAX_COMPONENTS) {
            return;
        }
        this.components.add(component);
        refresh();
    }

    public void removeComponent(int index) {
        if (index < 0 || index >= this.components.size()) {
            return;
        }
        this.components.remove(index);
        refresh();
    }

    public ArrayList<L> getComponents() {
        return this.components;
    }

    public void refresh() {
        int len = this.components.size();
        this.setSizeHeight(8 + len * LINE_HEIGHT);
        this.clearAllWidgets();

        int lineWidth = Math.min(this.getSizeWidth() - 2, DEFAULT_LINE_WIDTH);
        int lineX = Math.max(0, (this.getSizeWidth() - lineWidth) / 2);
        for (int i = 0; i < len; i++) {
            L component = this.components.get(i);
            component.prepareUiLineSyncToken("list:" + i + ":" + component.getClass().getName());
            WidgetGroup lineGroup = new WidgetGroup(lineX, 4 + i * LINE_HEIGHT, lineWidth, 20);
            component.createUiLine(lineGroup);
            if (this.lineStyle != null) {
                this.lineStyle.accept(i, lineGroup);
            }
            this.addWidget(lineGroup);
        }
    }
}
