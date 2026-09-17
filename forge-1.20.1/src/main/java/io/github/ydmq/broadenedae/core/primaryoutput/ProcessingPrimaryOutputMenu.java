package io.github.ydmq.broadenedae.core.primaryoutput;

public interface ProcessingPrimaryOutputMenu {
    boolean broadenedae$isSelectableMode();

    boolean broadenedae$isProcessingOutputPrimary(int slotIndex);

    void broadenedae$toggleProcessingOutputPrimary(int slotIndex);
}
