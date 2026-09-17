package io.github.ydmq.broadenedae.core.universalpattern.reborn;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;

import io.github.ydmq.broadenedae.core.nbt.ItemStackData;

public final class WildcardCraftingCell {
    private static final String SAMPLE_KEY = "sample";
    private static final String TAG_MODE_KEY = "tag_mode";
    private static final String TAG_KEY = "tag";

    private ItemStack sample;
    private WildcardPatternTag tag;
    private boolean tagMode;

    public WildcardCraftingCell(ItemStack sample, WildcardPatternTag tag, boolean tagMode) {
        this.sample = sample == null || sample.isEmpty() ? ItemStack.EMPTY : sample.copyWithCount(1);
        this.tag = tag == null ? WildcardPatternTag.EMPTY : tag;
        this.tagMode = tagMode;
    }

    public static WildcardCraftingCell empty() {
        return new WildcardCraftingCell(ItemStack.EMPTY, WildcardPatternTag.EMPTY, false);
    }

    public static WildcardCraftingCell deserialize(CompoundTag tag) {
        ItemStack sample = tag.contains(SAMPLE_KEY) ? ItemStackData.parseStack(tag.getCompound(SAMPLE_KEY))
                : ItemStack.EMPTY;
        WildcardPatternTag wildcardTag = tag.contains(TAG_KEY)
                ? WildcardPatternTag.fromTag(tag.getCompound(TAG_KEY))
                : sample.isEmpty() ? WildcardPatternTag.EMPTY : WildcardPatternTag.fromItem(sample.getItem());
        return new WildcardCraftingCell(sample, wildcardTag, tag.getBoolean(TAG_MODE_KEY));
    }

    public CompoundTag serialize() {
        CompoundTag tag = new CompoundTag();
        if (!this.sample.isEmpty()) {
            tag.put(SAMPLE_KEY, ItemStackData.saveStack(this.sample));
        }
        tag.put(TAG_KEY, this.tag.toTag());
        tag.putBoolean(TAG_MODE_KEY, this.tagMode);
        return tag;
    }

    public ItemStack sample() {
        return this.sample.copy();
    }

    public WildcardPatternTag tag() {
        return this.tag;
    }

    public boolean tagMode() {
        return this.tagMode;
    }

    public boolean isEmpty() {
        return this.sample.isEmpty();
    }

    public void setSample(ItemStack sample) {
        this.sample = sample == null || sample.isEmpty() ? ItemStack.EMPTY : sample.copyWithCount(1);
        if (!this.sample.isEmpty() && this.tagMode) {
            this.tag = WildcardPatternTag.fromItem(this.sample.getItem());
        } else if (this.sample.isEmpty()) {
            this.tag = WildcardPatternTag.EMPTY;
        }
    }

    public void setTagMode(boolean tagMode) {
        this.tagMode = tagMode;
        if (this.sample.isEmpty()) {
            this.tag = WildcardPatternTag.EMPTY;
        } else if (tagMode) {
            this.tag = WildcardPatternTag.fromItem(this.sample.getItem());
        } else {
            this.tag = WildcardPatternTag.exactItem(this.sample.getItem());
        }
    }

    public String displayName() {
        if (this.sample.isEmpty()) {
            return "";
        }
        if (this.tagMode) {
            return this.tag.displayName();
        }
        return this.sample.getHoverName().getString();
    }
}
