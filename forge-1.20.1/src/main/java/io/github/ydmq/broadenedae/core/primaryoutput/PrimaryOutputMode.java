package io.github.ydmq.broadenedae.core.primaryoutput;

public enum PrimaryOutputMode {
    ALL_OUTPUTS_PRIMARY("全部主产物"),
    SELECTABLE_OUTPUTS_PRIMARY("手动勾选");

    private final String displayName;

    PrimaryOutputMode(String displayName) {
        this.displayName = displayName;
    }

    public String displayName() {
        return displayName;
    }
}
