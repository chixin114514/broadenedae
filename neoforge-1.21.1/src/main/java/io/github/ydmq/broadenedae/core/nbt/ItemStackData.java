package io.github.ydmq.broadenedae.core.nbt;

import java.util.function.Consumer;
import java.util.function.Supplier;

import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

import io.github.ydmq.broadenedae.BroadenedAeMod;

/**
 * Minecraft 1.21 removed raw NBT from {@link ItemStack}. This mod's per-stack
 * {@link CompoundTag} schema is preserved verbatim inside the vanilla
 * {@code minecraft:custom_data} component, so existing worlds keep loading and no
 * schema key or structure changes.
 *
 * <p>All tag access must go through this helper: reading the component directly
 * anywhere else would break cache-key self-consistency (see
 * {@code WildcardPatternLogic#cacheIdentity}).
 */
public final class ItemStackData {
    private ItemStackData() {
    }

    /**
     * Returns a mutable copy of the stack's custom data; empty tag when the stack has none.
     * Mutations only take effect once written back with {@link #write(ItemStack, CompoundTag)}.
     */
    public static CompoundTag read(ItemStack stack) {
        return stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
    }

    /** Returns {@code null} when the stack carries no custom data, matching 1.20's {@code getTag()}. */
    public static CompoundTag readOrNull(ItemStack stack) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        return data == null || data.isEmpty() ? null : data.copyTag();
    }

    /** Writes custom data back onto the stack; removes the component when the tag is empty. */
    public static void write(ItemStack stack, CompoundTag tag) {
        if (tag == null || tag.isEmpty()) {
            stack.remove(DataComponents.CUSTOM_DATA);
        } else {
            stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        }
    }

    /** In-place read-modify-write, replacing 1.20's {@code stack.getOrCreateTag().putX(...)} chains. */
    public static void edit(ItemStack stack, Consumer<CompoundTag> mutator) {
        CompoundTag tag = read(stack);
        mutator.accept(tag);
        write(stack, tag);
    }

    /** Matches 1.20's {@code stack.hasTag()}. */
    public static boolean has(ItemStack stack) {
        return readOrNull(stack) != null;
    }

    /** Reads a named child compound tag, matching 1.20's {@code stack.getTagElement("k")} (null when absent). */
    public static CompoundTag childOrNull(ItemStack stack, String key) {
        CompoundTag tag = readOrNull(stack);
        return tag == null ? null : tag.getCompound(key);
    }

    /** In-place write of a named child compound tag onto the stack. */
    public static void editChild(ItemStack stack, String key, Consumer<CompoundTag> mutator) {
        edit(stack, tag -> {
            CompoundTag child = tag.getCompound(key);
            mutator.accept(child);
            tag.put(key, child);
        });
    }

    /**
     * Registers a client-side registry lookup used when no server runs in-process (multiplayer
     * client GUI serialization). Must be called from client-only code.
     */
    public static void setClientRegistryProvider(Supplier<HolderLookup.Provider> provider) {
        RegistryAwareNbt.setClientRegistryProvider(provider);
    }

    /**
     * Serializes a stack to the same NBT shape 1.20 wrote (empty stacks become an empty tag),
     * without throwing on a component the codec context cannot represent.
     */
    public static CompoundTag saveStack(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return new CompoundTag();
        }
        var encoded = ItemStack.OPTIONAL_CODEC.encodeStart(RegistryAwareNbt.ops(), stack);
        return encoded.result()
                .filter(tag -> tag instanceof CompoundTag)
                .map(tag -> (CompoundTag) tag)
                .orElseGet(() -> {
                    BroadenedAeMod.LOGGER.warn("Bridge could not serialize an ItemStack; dropping it instead of failing.");
                    return new CompoundTag();
                });
    }

    /** Inverse of {@link #saveStack(ItemStack)}; returns {@link ItemStack#EMPTY} for an empty or malformed tag. */
    public static ItemStack parseStack(CompoundTag tag) {
        if (tag == null || tag.isEmpty()) {
            return ItemStack.EMPTY;
        }
        return ItemStack.OPTIONAL_CODEC.parse(RegistryAwareNbt.ops(), tag).result().orElse(ItemStack.EMPTY);
    }
}
