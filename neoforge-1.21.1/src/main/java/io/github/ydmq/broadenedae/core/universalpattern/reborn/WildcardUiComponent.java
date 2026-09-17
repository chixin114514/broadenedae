package io.github.ydmq.broadenedae.core.universalpattern.reborn;

import com.lowdragmc.lowdraglib.gui.widget.WidgetGroup;

public interface WildcardUiComponent {
    default void prepareUiLineSyncToken(String token) {
    }

    void createUiLine(WidgetGroup group);

    default void onSave() {
    }
}
