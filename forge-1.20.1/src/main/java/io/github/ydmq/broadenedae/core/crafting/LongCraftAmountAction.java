package io.github.ydmq.broadenedae.core.crafting;

public final class LongCraftAmountAction {
    public long amount;
    public boolean craftMissingAmount;
    public boolean autoStart;

    @SuppressWarnings("unused")
    public LongCraftAmountAction() {
    }

    public LongCraftAmountAction(long amount, boolean craftMissingAmount, boolean autoStart) {
        this.amount = amount;
        this.craftMissingAmount = craftMissingAmount;
        this.autoStart = autoStart;
    }
}
